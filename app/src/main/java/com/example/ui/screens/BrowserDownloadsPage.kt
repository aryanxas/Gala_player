package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.LiveDownloadState
import com.example.data.local.BrowserDownloadEntity
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.OutfitFontFamily
import java.util.Locale

private enum class DownloadFilterTab(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    AUDIO("Audio"),
    FILES("Files"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

private data class ResolvedDownloadItem(
    val entity: BrowserDownloadEntity,
    val status: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val activeThreads: Int,
    val errorMessage: String,
    val effectiveUri: String,
    val host: String
)

private val DownloadSuccessGreen = Color(0xFF34D399)
private val DownloadPausedAmber = Color(0xFFFBBF24)
private val DownloadErrorRed = Color(0xFFFB7185)
private val DownloadVideoViolet = Color(0xFFA78BFA)
private val DownloadAudioCyan = Color(0xFF28D7F7)
private val DownloadImagePink = Color(0xFFF472B6)
private val DownloadArchiveAmber = Color(0xFFF59E0B)
private val DownloadApkGreen = Color(0xFF4ADE80)
private val DownloadDocBlue = Color(0xFF60A5FA)

@Composable
fun BrowserDownloadsPage(
    downloads: List<BrowserDownloadEntity>,
    liveStates: Map<Long, LiveDownloadState>,
    threadCount: Int,
    onBack: () -> Unit,
    onAddUrl: (String) -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onOpen: (BrowserDownloadEntity) -> Unit,
    onShare: (BrowserDownloadEntity) -> Unit,
    onDelete: (BrowserDownloadEntity) -> Unit,
    onClearCompleted: () -> Unit,
    onChangeThreadCount: (Int) -> Unit
) {
    BackHandler { onBack() }

    val atm = LocalGalaAtmosphere.current
    val glass = LocalGlassTokens.current
    val accent = atm.primary

    var activeFilter by remember { mutableStateOf(DownloadFilterTab.ALL) }
    var showAddUrlDialog by remember { mutableStateOf(false) }
    var showThreadMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val resolvedItems = remember(downloads, liveStates) {
        downloads.map { entity ->
            val live = liveStates[entity.id]
            val normalizedStatus = normalizeDownloadStatus(live?.status ?: entity.status)
            val downloaded = (live?.bytesDownloaded ?: entity.bytesDownloaded).coerceAtLeast(0L)
            val total = live?.totalBytes?.takeIf { it > 0L } ?: entity.totalBytes
            val speed = if (normalizedStatus == "running") (live?.speedBytesPerSec ?: 0L).coerceAtLeast(0L) else 0L
            val eta = if (normalizedStatus == "running") (live?.etaSeconds ?: -1L) else -1L
            val threads = (live?.activeThreads ?: 0).coerceAtLeast(0)
            val err = live?.errorMessage.orEmpty()
            val effectiveUri = live?.contentUri?.takeIf { it.isNotBlank() }
                ?: live?.localPath?.takeIf { it.isNotBlank() }
                ?: entity.localUri
            ResolvedDownloadItem(
                entity = entity,
                status = normalizedStatus,
                bytesDownloaded = downloaded,
                totalBytes = total,
                speedBytesPerSec = speed,
                etaSeconds = eta,
                activeThreads = threads,
                errorMessage = err,
                effectiveUri = effectiveUri,
                host = extractDownloadHost(entity.url)
            )
        }
    }

    val activeCount = remember(resolvedItems) {
        resolvedItems.count { it.status == "queued" || it.status == "running" || it.status == "paused" }
    }
    val completedCount = remember(resolvedItems) {
        resolvedItems.count { it.status == "completed" }
    }
    val failedCount = remember(resolvedItems) {
        resolvedItems.count { it.status == "failed" || it.status == "cancelled" }
    }
    val totalSavedBytes = remember(resolvedItems) {
        resolvedItems.sumOf { item ->
            if (item.status == "completed") {
                if (item.totalBytes > 0L) item.totalBytes else item.bytesDownloaded
            } else 0L
        }
    }
    val combinedSpeed = remember(resolvedItems) {
        resolvedItems.sumOf { if (it.status == "running") it.speedBytesPerSec else 0L }
    }

    val videoCount = remember(resolvedItems) {
        resolvedItems.count { it.entity.mimeType.startsWith("video/", true) || com.example.browser.BrowserShieldsPolicy.isAudioOrVideoFileName(it.entity.fileName) && !isAudioFile(it.entity) }
    }
    val audioCount = remember(resolvedItems) {
        resolvedItems.count { isAudioFile(it.entity) }
    }
    val filesCount = remember(resolvedItems) {
        resolvedItems.count { !it.entity.mimeType.startsWith("video/", true) && !isAudioFile(it.entity) && !com.example.browser.BrowserShieldsPolicy.isAudioOrVideoFileName(it.entity.fileName) }
    }

    val filteredItems = remember(resolvedItems, activeFilter) {
        when (activeFilter) {
            DownloadFilterTab.ALL -> resolvedItems
            DownloadFilterTab.VIDEO -> resolvedItems.filter {
                it.entity.mimeType.startsWith("video/", true) || (com.example.browser.BrowserShieldsPolicy.isAudioOrVideoFileName(it.entity.fileName) && !isAudioFile(it.entity))
            }
            DownloadFilterTab.AUDIO -> resolvedItems.filter { isAudioFile(it.entity) }
            DownloadFilterTab.FILES -> resolvedItems.filter {
                !it.entity.mimeType.startsWith("video/", true) && !isAudioFile(it.entity) && !com.example.browser.BrowserShieldsPolicy.isAudioOrVideoFileName(it.entity.fileName)
            }
            DownloadFilterTab.ACTIVE -> resolvedItems.filter {
                it.status == "queued" || it.status == "running" || it.status == "paused"
            }
            DownloadFilterTab.COMPLETED -> resolvedItems.filter { it.status == "completed" }
            DownloadFilterTab.FAILED -> resolvedItems.filter {
                it.status == "failed" || it.status == "cancelled"
            }
        }
    }

    val bgBrush = remember(accent) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0A1118),
                Color(0xFF070C12),
                Color(0xFF04070B)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .testTag("browser_downloads_page")
    ) {
        // Subtle ambient top radial glow matching Gala dark glass aesthetic
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Crisp top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("downloads_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Downloads",
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            color = Color.White,
                            maxLines = 1
                        )
                        AnimatedVisibility(
                            visible = activeCount > 0,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(180))
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.18f),
                                border = BorderStroke(0.7.dp, accent.copy(alpha = 0.48f))
                            ) {
                                Text(
                                    text = if (combinedSpeed > 0L) {
                                        "$activeCount • ${formatSpeed(combinedSpeed)}"
                                    } else {
                                        "$activeCount active"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    color = accent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Downloads/Gala Player • HTTP Range engine",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Thread-speed selector chip (4x / 8x / 16x)
                Box {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = glass.pillActiveFill,
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { showThreadMenu = true }
                            .testTag("downloads_thread_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = "Parallel threads",
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${threadCount.coerceIn(1, 16)}x",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showThreadMenu,
                        onDismissRequest = { showThreadMenu = false },
                        containerColor = glass.modalFill
                    ) {
                        listOf(4, 8, 16).forEach { count ->
                            val selected = threadCount == count
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${count}x parallel threads${if (count == 8) " (Balanced)" else if (count == 16) " (Turbo)" else ""}",
                                        color = if (selected) accent else Color.White,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showThreadMenu = false
                                    onChangeThreadCount(count)
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { showAddUrlDialog = true },
                    modifier = Modifier.testTag("downloads_add_url_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add download URL",
                        tint = Color.White
                    )
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("downloads_overflow_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Download options",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = glass.modalFill
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add download URL", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White) },
                            onClick = {
                                showOverflowMenu = false
                                showAddUrlDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Clear completed",
                                    color = if (completedCount > 0) Color.White else glass.textMuted
                                )
                            },
                            enabled = completedCount > 0,
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = if (completedCount > 0) DownloadErrorRed else glass.textMuted
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onClearCompleted()
                            }
                        )
                    }
                }
            }

            // Summary stats strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DownloadStatCard(
                    label = "Active",
                    value = activeCount.toString(),
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                DownloadStatCard(
                    label = "Done",
                    value = completedCount.toString(),
                    accent = DownloadSuccessGreen,
                    modifier = Modifier.weight(1f)
                )
                DownloadStatCard(
                    label = "Saved",
                    value = if (totalSavedBytes > 0L) formatPageBytes(totalSavedBytes) else "0 B",
                    accent = Color(0xFF93C5FD),
                    modifier = Modifier.weight(1.2f)
                )
                DownloadStatCard(
                    label = "Speed",
                    value = if (combinedSpeed > 0L) formatSpeed(combinedSpeed) else "—",
                    accent = DownloadPausedAmber,
                    modifier = Modifier.weight(1.25f)
                )
            }

            // Filter chips row
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = DownloadFilterTab.entries,
                    key = { it.name }
                ) { tab ->
                    val count = when (tab) {
                        DownloadFilterTab.ALL -> resolvedItems.size
                        DownloadFilterTab.VIDEO -> videoCount
                        DownloadFilterTab.AUDIO -> audioCount
                        DownloadFilterTab.FILES -> filesCount
                        DownloadFilterTab.ACTIVE -> activeCount
                        DownloadFilterTab.COMPLETED -> completedCount
                        DownloadFilterTab.FAILED -> failedCount
                    }
                    val selected = activeFilter == tab
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) accent else glass.pillUnselectedFill,
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = if (selected) accent else glass.rimBottomColor.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { activeFilter = tab }
                            .testTag("downloads_filter_${tab.name.lowercase(Locale.ROOT)}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) Color(0xFF04080C) else Color.White
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.Black.copy(alpha = 0.20f)
                                        else Color.White.copy(alpha = 0.12f)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) Color(0xFF04080C) else glass.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Main download list or per-filter empty state
            if (filteredItems.isEmpty()) {
                DownloadsEmptyState(
                    filter = activeFilter,
                    accent = accent,
                    onAddUrl = { showAddUrlDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = filteredItems,
                        key = { it.entity.id },
                        contentType = { it.status }
                    ) { item ->
                        DownloadItemCard(
                            item = item,
                            accent = accent,
                            onPause = { onPause(item.entity.id) },
                            onResume = { onResume(item.entity.id) },
                            onRetry = { onRetry(item.entity.id) },
                            onCancel = { onCancel(item.entity.id) },
                            onOpen = {
                                val enriched = if (item.effectiveUri != item.entity.localUri) {
                                    item.entity.copy(localUri = item.effectiveUri)
                                } else item.entity
                                onOpen(enriched)
                            },
                            onShare = {
                                val enriched = if (item.effectiveUri != item.entity.localUri) {
                                    item.entity.copy(localUri = item.effectiveUri)
                                } else item.entity
                                onShare(enriched)
                            },
                            onDelete = { onDelete(item.entity) }
                        )
                    }
                }
            }
        }
    }

    if (showAddUrlDialog) {
        AddDownloadUrlDialog(
            accent = accent,
            threadCount = threadCount,
            onConfirm = { url ->
                showAddUrlDialog = false
                onAddUrl(url)
            },
            onDismiss = { showAddUrlDialog = false }
        )
    }
}

@Composable
private fun DownloadStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = glass.tileFrameFill,
        border = BorderStroke(0.7.dp, glass.rimTopColor.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.7.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = glass.textSecondary,
                maxLines = 1
            )
            Text(
                text = value,
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DownloadItemCard(
    item: ResolvedDownloadItem,
    accent: Color,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val (typeIcon, typeTint) = remember(item.entity.mimeType, item.entity.fileName) {
        resolveFileTypeBadge(item.entity.mimeType, item.entity.fileName)
    }
    val statusColor = when (item.status) {
        "running" -> accent
        "queued" -> accent.copy(alpha = 0.78f)
        "paused" -> DownloadPausedAmber
        "completed" -> DownloadSuccessGreen
        "failed", "cancelled" -> DownloadErrorRed
        else -> glass.textSecondary
    }
    val isActive = item.status == "running" || item.status == "queued" || item.status == "paused"
    val isCompleted = item.status == "completed"
    val isFailedOrCancelled = item.status == "failed" || item.status == "cancelled"
    val progress = if (item.totalBytes > 0L) {
        (item.bytesDownloaded.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val statusPillText = remember(
        item.status,
        item.activeThreads,
        item.speedBytesPerSec,
        item.etaSeconds,
        item.errorMessage
    ) {
        when (item.status) {
            "running" -> buildList {
                if (item.activeThreads > 0) add("${item.activeThreads}x")
                if (item.speedBytesPerSec > 0L) add(formatSpeed(item.speedBytesPerSec))
                if (item.etaSeconds >= 0L) add("ETA ${formatEta(item.etaSeconds)}")
            }.joinToString(" • ").ifBlank { "Downloading" }
            "queued" -> "Queued"
            "paused" -> "Paused"
            "completed" -> "Completed"
            "cancelled" -> "Cancelled"
            "failed" -> "Failed"
            else -> item.status.replaceFirstChar { it.uppercase(Locale.ROOT) }
        }
    }

    val sizeSummary = when {
        item.totalBytes > 0L && isCompleted -> formatPageBytes(item.totalBytes)
        item.totalBytes > 0L -> "${formatPageBytes(item.bytesDownloaded)} / ${formatPageBytes(item.totalBytes)} (${(progress * 100f).toInt()}%)"
        item.bytesDownloaded > 0L -> formatPageBytes(item.bytesDownloaded)
        else -> if (item.status == "queued") "Waiting for server…" else "Size unknown"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = glass.rowFill,
        border = BorderStroke(
            width = if (item.status == "running") 1.dp else 0.7.dp,
            color = if (item.status == "running") accent.copy(alpha = 0.42f) else glass.rimTopColor.copy(alpha = 0.22f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isCompleted, onClick = onOpen)
            .testTag("download_item_${item.entity.id}")
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // File-type icon badge
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(typeTint.copy(alpha = 0.16f))
                        .border(0.8.dp, typeTint.copy(alpha = 0.36f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.entity.fileName.ifBlank { "download" },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (item.host.isNotBlank()) {
                            Text(
                                text = item.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(statusColor.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusPillText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // GPU-accelerated progress bar (zero layout churn via scaleX)
            if (isActive || isFailedOrCancelled) {
                GpuDownloadProgressBar(
                    progress = progress,
                    isIndeterminate = item.status == "running" && item.totalBytes <= 0L,
                    color = statusColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp)
                        .height(5.dp)
                )
            }

            // Bottom meta + contextual action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sizeSummary,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isFailedOrCancelled && item.errorMessage.isNotBlank()) {
                        Text(
                            text = item.errorMessage,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = DownloadErrorRed.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when {
                    item.status == "running" || item.status == "queued" -> {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = "Pause download",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel download",
                                tint = DownloadErrorRed,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    item.status == "paused" -> {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume download",
                                tint = accent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel download",
                                tint = DownloadErrorRed,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    isFailedOrCancelled -> {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry download",
                                tint = accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete download",
                                tint = glass.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    isCompleted -> {
                        val isMedia = com.example.browser.BrowserShieldsPolicy.isAudioOrVideoFileName(item.entity.fileName) ||
                            item.entity.mimeType.startsWith("video/", true) ||
                            item.entity.mimeType.startsWith("audio/", true)
                        if (isMedia) {
                            IconButton(
                                onClick = onOpen,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play in Gala",
                                    tint = DownloadSuccessGreen,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onOpen,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = "Open file",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share file",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete file",
                                tint = glass.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GpuDownloadProgressBar(
    progress: Float,
    isIndeterminate: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val startOrigin = remember { TransformOrigin(0f, 0.5f) }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
    ) {
        if (isIndeterminate) {
            val transition = rememberInfiniteTransition(label = "dlShimmer")
            val phase by transition.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "dlShimmerPhase"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = size.width * (phase * 2.6f)
                    }
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(color.copy(alpha = 0.2f), color, color.copy(alpha = 0.2f))
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = progress.coerceIn(0f, 1f)
                        transformOrigin = startOrigin
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun DownloadsEmptyState(
    filter: DownloadFilterTab,
    accent: Color,
    onAddUrl: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    val (icon, title, subtitle) = when (filter) {
        DownloadFilterTab.ALL -> Triple(
            Icons.Rounded.Download,
            "No downloads yet",
            "Tap any download link in the browser or paste a direct HTTP/HTTPS URL to accelerate it with parallel chunks."
        )
        DownloadFilterTab.VIDEO -> Triple(
            Icons.Rounded.Videocam,
            "No video downloads",
            "Detected MP4, WebM, and HLS video downloads will appear here."
        )
        DownloadFilterTab.AUDIO -> Triple(
            Icons.Rounded.MusicNote,
            "No audio downloads",
            "Saved MP3, M4A, and audio downloads will appear here."
        )
        DownloadFilterTab.FILES -> Triple(
            Icons.Rounded.InsertDriveFile,
            "No document or archive files",
            "APKs, PDFs, ZIPs, and other downloaded files will appear here."
        )
        DownloadFilterTab.ACTIVE -> Triple(
            Icons.Rounded.Speed,
            "No active downloads",
            "Queued, running, and paused downloads will appear here with live thread speed and ETA."
        )
        DownloadFilterTab.COMPLETED -> Triple(
            Icons.Rounded.CheckCircle,
            "Nothing completed yet",
            "Finished files are saved to Downloads/Gala Player and ready to open or share."
        )
        DownloadFilterTab.FAILED -> Triple(
            Icons.Rounded.ErrorOutline,
            "No failed downloads",
            "Any interrupted or cancelled downloads will appear here so you can retry them in one tap."
        )
    }

    Box(
        modifier = modifier.padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .border(0.8.dp, accent.copy(alpha = 0.36f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary,
                textAlign = TextAlign.Center
            )
            if (filter == DownloadFilterTab.ALL) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onAddUrl,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color(0xFF04080C)
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("downloads_empty_add_url")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add URL", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AddDownloadUrlDialog(
    accent: Color,
    threadCount: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalGlassTokens.current
    var urlInput by remember { mutableStateOf("") }
    val trimmed = urlInput.trim()
    val isValid = remember(trimmed) {
        val lower = trimmed.lowercase(Locale.ROOT)
        (lower.startsWith("https://") || lower.startsWith("http://")) && trimmed.length > 10
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.modalFill,
        title = {
            Text(
                text = "New Download",
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a direct HTTP or HTTPS link. Uses up to ${threadCount.coerceIn(1, 16)} parallel Range connections when supported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://example.com/file.mp4") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = glass.rimBottomColor.copy(alpha = 0.6f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("downloads_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmed) },
                enabled = isValid,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color(0xFF04080C)
                ),
                modifier = Modifier.testTag("downloads_url_confirm")
            ) {
                Text("Download", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = glass.textSecondary)
            }
        }
    )
}

private fun normalizeDownloadStatus(raw: String): String {
    return when (raw.trim().lowercase(Locale.ROOT)) {
        "pending", "queued" -> "queued"
        "running", "downloading" -> "running"
        "paused" -> "paused"
        "completed", "done", "success" -> "completed"
        "cancelled", "canceled" -> "cancelled"
        "failed", "error" -> "failed"
        else -> "queued"
    }
}

private fun extractDownloadHost(url: String): String {
    return runCatching {
        Uri.parse(url).host.orEmpty().removePrefix("www.")
    }.getOrDefault("")
}

private fun isAudioFile(entity: BrowserDownloadEntity): Boolean {
    if (entity.mimeType.startsWith("audio/", ignoreCase = true)) return true
    val ext = entity.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")
}

private fun resolveFileTypeBadge(mimeType: String, fileName: String): Pair<ImageVector, Color> {
    val mime = mimeType.lowercase(Locale.ROOT)
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts") ->
            Icons.Rounded.Videocam to DownloadVideoViolet
        mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "flac", "wav", "ogg", "opus", "aac") ->
            Icons.Rounded.MusicNote to DownloadAudioCyan
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") ->
            Icons.Rounded.Image to DownloadImagePink
        mime == "application/vnd.android.package-archive" || ext == "apk" ->
            Icons.Rounded.Android to DownloadApkGreen
        mime.contains("zip") || mime.contains("rar") || mime.contains("7z") || mime.contains("tar") ||
            ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") ->
            Icons.Rounded.FolderZip to DownloadArchiveAmber
        mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document") ||
            ext in setOf("pdf", "doc", "docx", "txt", "csv", "xls", "xlsx", "ppt", "pptx", "json", "epub") ->
            Icons.Rounded.Description to DownloadDocBlue
        else -> Icons.Rounded.InsertDriveFile to Color(0xFF94A3B8)
    }
}

private fun formatPageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"
    val kb = safe / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

private fun formatSpeed(bytesPerSec: Long): String = "${formatPageBytes(bytesPerSec)}/s"

private fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    return when {
        s < 60L -> "${s}s"
        s < 3600L -> "${s / 60L}m ${s % 60L}s"
        else -> "${s / 3600L}h ${(s % 3600L) / 60L}m"
    }
}
