package com.example.ui.screens

import android.view.Choreographer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.GalaApplication
import com.example.diagnostics.PerformanceSnapshot
import com.example.diagnostics.PerformanceTracker
import com.example.ui.theme.LocalGalaAtmosphere
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Developer Performance Diagnostics screen.
 * Displays ONLY real, measured runtime telemetry (shows "—" when unmeasured).
 * Choreographer frame sampling runs strictly while this screen is active so background
 * CPU & battery usage remain zero.
 */
@Composable
fun PerformanceDiagnosticsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val atm = LocalGalaAtmosphere.current
    val context = LocalContext.current
    val galaApp = context.applicationContext as? GalaApplication
    val scope = rememberCoroutineScope()

    var snap by remember { mutableStateOf(PerformanceTracker.captureSnapshot(context)) }
    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        cacheSizeBytes = withContext(Dispatchers.IO) { galaApp?.totalCacheSizeBytes() ?: 0L }
    }

    // Observe Choreographer frame timing ONLY while this screen is open
    DisposableEffect(Unit) {
        var lastFrameNs = 0L
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (lastFrameNs > 0L) {
                    val deltaMs = (frameTimeNanos - lastFrameNs) / 1_000_000L
                    PerformanceTracker.recordFrame(deltaMs, budgetMs = 17L)
                }
                lastFrameNs = frameTimeNanos
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        Choreographer.getInstance().postFrameCallback(callback)
        onDispose {
            Choreographer.getInstance().removeFrameCallback(callback)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(atm.backgroundTop, atm.backgroundBase)))
            .testTag("performance_diagnostics_screen")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "perf_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("perf_diag_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = atm.textPrimary)
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Performance Diagnostics",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary
                        )
                        Text(
                            text = "Developer telemetry · real measured values only",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary
                        )
                    }
                }
            }

            item(key = "perf_actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            snap = PerformanceTracker.captureSnapshot(context)
                            scope.launch {
                                cacheSizeBytes = withContext(Dispatchers.IO) { galaApp?.totalCacheSizeBytes() ?: 0L }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color(0xFF061117)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("perf_refresh_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Refresh")
                    }
                    OutlinedButton(
                        onClick = {
                            PerformanceTracker.resetCounters()
                            snap = PerformanceTracker.captureSnapshot(context)
                            statusMessage = "Session counters reset."
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("perf_reset_btn")
                    ) {
                        Text("Reset counters")
                    }
                }
            }

            if (statusMessage != null) {
                item(key = "perf_status") {
                    Text(statusMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color(0xFF00E5FF))
                }
            }

            item(key = "perf_startup") {
                DiagCard("Startup & Feed") {
                    MetricRow("Cold startup (to first Home)", fmtMs(snap.coldStartupMs))
                    MetricRow("Warm startup", fmtMs(snap.warmStartupMs))
                    MetricRow("Home feed load duration", fmtMs(snap.lastFeedLoadMs))
                    MetricRow("Recommendation generation", fmtMs(snap.lastRecommendationGenMs))
                    MetricRow("Pagination response time", fmtMs(snap.lastPaginationMs))
                }
            }

            item(key = "perf_artwork") {
                DiagCard("Artwork & Network Cache") {
                    MetricRow("Artwork cache hit rate", fmtPct(snap.artworkCacheHitRatePct))
                    MetricRow("Artwork memory hits", "${snap.artworkMemHits}")
                    MetricRow("Artwork disk hits", "${snap.artworkDiskHits}")
                    MetricRow("Artwork network loads", "${snap.artworkNetworkLoads}")
                    MetricRow("Artwork load errors", "${snap.artworkErrors}")
                    MetricRow("Feed/query cache hit rate", fmtPct(snap.networkCacheHitRatePct))
                    MetricRow("Network requests / cached / deduped", "${snap.networkRequests} / ${snap.networkCacheHits} / ${snap.networkDeduped}")
                    MetricRow("Disk cache size (feed + artwork)", fmtBytes(cacheSizeBytes))
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                galaApp?.clearAllAppCaches()
                                cacheSizeBytes = withContext(Dispatchers.IO) { galaApp?.totalCacheSizeBytes() ?: 0L }
                                statusMessage = "Feed & artwork caches cleared."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("perf_clear_cache_btn")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear feed & artwork cache")
                    }
                }
            }

            item(key = "perf_memory") {
                DiagCard("Memory & Rendering") {
                    MetricRow("Java heap used / max", "${fmtMb(snap.usedJavaHeapMb)} / ${fmtMb(snap.maxJavaHeapMb)}")
                    MetricRow("Native heap allocated", fmtMb(snap.nativeHeapMb))
                    MetricRow("Available system RAM", if (snap.availableSystemMb >= 0) "${snap.availableSystemMb} MB" else "—")
                    MetricRow("Dropped frames (this view)", "${snap.droppedFrames} / ${snap.totalFrames}")
                }
            }

            item(key = "perf_db_playback") {
                DiagCard("Database & Playback") {
                    MetricRow("Room taste queries", "${snap.dbQueryCount}")
                    MetricRow("Last / avg DB query", "${fmtMs(snap.lastDbQueryMs)} / ${if (snap.avgDbQueryMs >= 0) String.format(Locale.US, "%.1f ms", snap.avgDbQueryMs) else "—"}")
                    MetricRow("Last playback start", fmtMs(snap.lastPlaybackStartMs))
                    MetricRow("Buffering events", "${snap.playbackBufferCount}")
                    MetricRow("Last buffer duration", fmtMs(snap.lastBufferDurationMs))
                }
            }
        }
    }
}

@Composable
private fun DiagCard(title: String, content: @Composable () -> Unit) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = atm.surfaceCard.copy(alpha = 0.90f),
        border = BorderStroke(0.8.dp, atm.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))
            content()
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    val atm = LocalGalaAtmosphere.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = atm.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = atm.textPrimary)
    }
}

private fun fmtMs(ms: Long): String = if (ms >= 0L) "$ms ms" else "—"
private fun fmtPct(pct: Double): String = if (pct >= 0.0) String.format(Locale.US, "%.1f%%", pct) else "—"
private fun fmtMb(mb: Double): String = String.format(Locale.US, "%.1f MB", mb)
private fun fmtBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
