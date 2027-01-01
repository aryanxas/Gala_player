package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.example.ui.components.GalaMotion
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.components.NoMediaLoopVideo
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.video.BackgroundVideoAudioHolder
import com.example.video.LocalVideoItem
import com.example.video.PrivateVaultManager
import com.example.video.VaultAutoLockMode
import com.example.video.VaultCooldownPolicy
import com.example.video.VaultMoveResult
import com.example.video.VaultVideoEntry
import com.example.video.VideoAspectMode
import com.example.video.VideoFilterScope
import com.example.video.VideoFolder
import com.example.video.VideoFormatUtils
import com.example.video.VideoLibraryRepository
import com.example.video.VideoOrientationMode
import com.example.video.VideoPlayerSettings
import com.example.video.VideoPlayerStore
import com.example.video.VideoPlayerViewerOverlay
import com.example.video.VideoPlaylist
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GalaApplication
import com.example.share.ShareFormatCategory
import com.example.share.ShareTaskStatus
import com.example.ui.components.ActiveShareDownloadsStrip
import com.example.ui.components.AnimatedDownloadProgressIconButton
import com.example.video.VideoResumeMode
import com.example.video.VideoSortField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private val VideoAccentBlue = Color(0xFF3B82F6)
private val VideoSurfaceDark = Color(0xFF101318)
private val VideoPillFill = Color(0xFF18202B)
private val VideoSheetBg = Color(0xFF1E2025)
private val VideoFolderIconGray = Color(0xFF6B7078)
private val VideoMutedText = Color(0xFF9CA3AF)

private sealed interface VideoBrowserSubView {
    data object Root : VideoBrowserSubView
    data class FolderDetail(val folderPath: String, val fallbackTitle: String) : VideoBrowserSubView
    data object PrivateFolder : VideoBrowserSubView
    data object RecentlyAdded : VideoBrowserSubView
    data object AllVideos : VideoBrowserSubView
    data object Playlists : VideoBrowserSubView
    data class PlaylistDetail(val playlistId: String) : VideoBrowserSubView
    data object Settings : VideoBrowserSubView
    data object HiddenManager : VideoBrowserSubView
}

private sealed interface VideoSheetTarget {
    data class FolderTarget(val folder: VideoFolder, val isHidden: Boolean, val isPrivate: Boolean) : VideoSheetTarget
    data class VideoTarget(val video: LocalVideoItem, val isHidden: Boolean, val isPrivate: Boolean) : VideoSheetTarget
}

/**
 * Offline GALA Video Player screen matching the clean Arc-inspired layout:
 * - White "GALA" header (with white G mark) + Settings gear near top-right
 * - Bottom navigation bar remains intact on all library views
 * - Quick-action pills: Private Folder, Recently Added, Playlists, All Videos
 * - Folder rows with overflow menu bottom sheet + Properties dialog
 * - Inside each folder: rounded video thumbnail with duration overlay + full filename (including extension!)
 * - Built-in fullscreen Media3 ExoPlayer viewer + GALA Video Player Settings screen (no Premium upsell)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    contentPadding: PaddingValues = PaddingValues(),
    onPauseMusicPlayer: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onFullscreenViewerChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val atm = LocalGalaAtmosphere.current
    val store = remember(context) { VideoPlayerStore(context) }
    val vaultManager = remember(context) { PrivateVaultManager(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val shareDownloadManager = remember(context) {
        (context.applicationContext as? GalaApplication)?.shareMediaDownloadManager
    }
    val allShareTasks = shareDownloadManager?.tasks?.collectAsStateWithLifecycle()?.value.orEmpty()
    val videoShareTasks = remember(allShareTasks) {
        allShareTasks.filter { it.category == ShareFormatCategory.VIDEO }
    }
    val activeVideoTask = remember(videoShareTasks) { videoShareTasks.firstOrNull { it.isRunning } }
    val completedVideoCount = remember(videoShareTasks) { videoShareTasks.count { it.status == ShareTaskStatus.COMPLETED } }
    val completedVideoTick = shareDownloadManager?.completedVideoTick?.collectAsStateWithLifecycle()?.value ?: 0
    var showVideoDownloadStrip by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableStateOf(0) }

    LaunchedEffect(completedVideoTick) {
        if (completedVideoTick > 0) {
            refreshTrigger++
        }
    }
    LaunchedEffect(activeVideoTask?.id) {
        if (activeVideoTask != null) showVideoDownloadStrip = true
    }

    var settings by remember { mutableStateOf(store.loadSettings()) }
    var hiddenFolders by remember { mutableStateOf(store.loadHiddenFolders()) }
    var privateFolders by remember { mutableStateOf(store.loadPrivateFolders()) }
    var hiddenVideos by remember { mutableStateOf(store.loadHiddenVideos()) }
    var privateVideos by remember { mutableStateOf(store.loadPrivateVideos()) }
    var aliases by remember { mutableStateOf(store.loadAliases()) }
    var playlists by remember { mutableStateOf(store.loadPlaylists()) }
    var recentKeys by remember { mutableStateOf(store.loadRecentKeys()) }

    var allScannedVideos by remember { mutableStateOf<List<LocalVideoItem>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }

    var subView by remember { mutableStateOf<VideoBrowserSubView>(VideoBrowserSubView.Root) }
    var filterScope by remember { mutableStateOf(VideoFilterScope.ALL_FOLDERS) }
    var showFilterDropdown by remember { mutableStateOf(false) }
    var showSortDropdown by remember { mutableStateOf(false) }

    var activeSheetTarget by remember { mutableStateOf<VideoSheetTarget?>(null) }
    var propertiesTarget by remember { mutableStateOf<VideoSheetTarget?>(null) }
    var renameTarget by remember { mutableStateOf<VideoSheetTarget?>(null) }
    var deleteTarget by remember { mutableStateOf<VideoSheetTarget?>(null) }
    var addToPlaylistVideo by remember { mutableStateOf<LocalVideoItem?>(null) }
    var addToPlaylistFolder by remember { mutableStateOf<VideoFolder?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    var viewerPlaylist by remember { mutableStateOf<List<LocalVideoItem>?>(null) }
    var viewerStartIndex by remember { mutableStateOf(0) }
    var lastViewerPlaylist by remember { mutableStateOf<List<LocalVideoItem>?>(null) }
    var lastViewerStartIndex by remember { mutableStateOf(0) }
    LaunchedEffect(viewerPlaylist, viewerStartIndex) {
        val current = viewerPlaylist
        if (current != null) {
            lastViewerPlaylist = current
            lastViewerStartIndex = viewerStartIndex
        }
    }

    // Encrypted Private Vault state
    var vaultConfigured by remember { mutableStateOf(vaultManager.isConfigured()) }
    var vaultUnlocked by remember { mutableStateOf(false) }
    var vaultEntries by remember { mutableStateOf<List<VaultVideoEntry>>(emptyList()) }
    var vaultAuthError by remember { mutableStateOf<String?>(null) }
    var vaultAuthBusy by remember { mutableStateOf(false) }
    var vaultOpTitle by remember { mutableStateOf<String?>(null) }
    var vaultOpSubtitle by remember { mutableStateOf("") }
    var vaultOpProgress by remember { mutableStateOf(0f) }
    var vaultDeleteConfirmEntry by remember { mutableStateOf<VaultVideoEntry?>(null) }
    var pendingMoveVideos by remember { mutableStateOf<List<LocalVideoItem>?>(null) }
    var showVaultGateModal by remember { mutableStateOf(false) }
    var pendingDeleteSenders by remember { mutableStateOf<List<IntentSender>>(emptyList()) }
    var pendingDeletedVideoKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var deleteDialogInFlight by remember { mutableStateOf(false) }
    var deleteDialogLaunchTimeMs by remember { mutableStateOf(0L) }
    var vaultFileCount by remember { mutableStateOf(0) }
    val haptic = LocalHapticFeedback.current
    var vaultLockoutUntilMs by remember { mutableStateOf(store.getVaultLockoutUntilMs()) }
    var vaultNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var vaultBackgroundedAtMs by remember { mutableStateOf(0L) }
    val vaultCooldownRemainingMs = VaultCooldownPolicy.remainingCooldownMs(vaultLockoutUntilMs, vaultNowMs)

    LaunchedEffect(vaultLockoutUntilMs) {
        if (vaultLockoutUntilMs <= 0L) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            vaultNowMs = now
            if (now >= vaultLockoutUntilMs) break
            delay(500L)
        }
    }

    fun reloadMetadataFromStore() {
        recentKeys = store.loadRecentKeys()
        playlists = store.loadPlaylists()
        hiddenVideos = store.loadHiddenVideos()
        privateVideos = store.loadPrivateVideos()
        aliases = store.loadAliases()
    }

    // Keep encrypted vault file count cached off the Compose main thread
    LaunchedEffect(vaultManager, vaultEntries.size, vaultUnlocked, showVaultGateModal, refreshTrigger) {
        vaultFileCount = withContext(Dispatchers.IO) { vaultManager.vaultFileCount() }
    }

    // Screen-level FLAG_SECURE protects transitions between unlocked vault list and vault playback
    val isVaultSensitiveVisible = vaultUnlocked ||
        viewerPlaylist?.any { it.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME } == true
    DisposableEffect(isVaultSensitiveVisible, context) {
        val win = context.findVideoScreenActivity()?.window
        val hadSecure = win != null && (win.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (isVaultSensitiveVisible && win != null && !hadSecure) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (isVaultSensitiveVisible && win != null && !hadSecure) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    fun lockAndWipeVault() {
        val wasPlayingVault = viewerPlaylist?.any { it.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME } == true
        val hadVaultInRetained = lastViewerPlaylist?.any { it.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME } == true
        if (wasPlayingVault) {
            viewerPlaylist = null
            onFullscreenViewerChanged(false)
        }
        if (hadVaultInRetained) {
            lastViewerPlaylist = null
        }
        vaultManager.lockAndWipe()
        vaultEntries = emptyList()
        vaultUnlocked = false
        vaultAuthError = null
        vaultAuthBusy = false
    }

    val deleteIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        deleteDialogInFlight = false
        if (result.resultCode == Activity.RESULT_OK && pendingDeletedVideoKeys.isNotEmpty()) {
            pendingDeletedVideoKeys.forEach { key ->
                VideoLibraryRepository.removeFromThumbCache(key)
                store.removeVideoKeyFromAllStores(key)
            }
            pendingDeletedVideoKeys = emptyList()
            reloadMetadataFromStore()
            onShowMessage("Deleted")
        } else if (pendingDeletedVideoKeys.isNotEmpty()) {
            pendingDeletedVideoKeys = emptyList()
        }
        pendingDeleteSenders = pendingDeleteSenders.drop(1)
        refreshTrigger++
    }

    LaunchedEffect(pendingDeleteSenders) {
        val next = pendingDeleteSenders.firstOrNull() ?: return@LaunchedEffect
        deleteDialogInFlight = true
        deleteDialogLaunchTimeMs = System.currentTimeMillis()
        runCatching {
            deleteIntentLauncher.launch(IntentSenderRequest.Builder(next).build())
        }.onFailure {
            deleteDialogInFlight = false
            pendingDeletedVideoKeys = emptyList()
            pendingDeleteSenders = pendingDeleteSenders.drop(1)
        }
    }

    fun executeMoveToVault(targets: List<LocalVideoItem>) {
        if (targets.isEmpty()) return
        scope.launch {
            vaultOpTitle = "Encrypting Private Folder"
            vaultOpProgress = 0f
            var movedCount = 0
            val deleteSenders = ArrayList<IntentSender>()
            for ((idx, video) in targets.withIndex()) {
                if (idx > 0 && !vaultManager.isUnlocked) {
                    onShowMessage("Vault locked — ${targets.size - idx} remaining video(s) skipped")
                    break
                }
                vaultOpSubtitle = "Encrypting ${idx + 1}/${targets.size}: ${video.fileName}"
                val result = vaultManager.moveVideoToVault(video) { p ->
                    vaultOpProgress = ((idx + p) / targets.size.toFloat()).coerceIn(0f, 1f)
                }
                when (result) {
                    is VaultMoveResult.Success -> {
                        movedCount++
                        VideoLibraryRepository.removeFromThumbCache(video.stableKey)
                        store.removeVideoKeyFromAllStores(video.stableKey)
                        if (result.deleteIntentSender != null && !result.originalDeleted) {
                            deleteSenders.add(result.deleteIntentSender)
                        }
                    }
                    is VaultMoveResult.Failure -> {
                        onShowMessage(result.message)
                    }
                }
            }
            vaultOpTitle = null
            vaultOpProgress = 0f
            reloadMetadataFromStore()
            if (vaultUnlocked) {
                vaultEntries = vaultManager.getCurrentEntries()
            }
            if (deleteSenders.isNotEmpty()) {
                pendingDeleteSenders = pendingDeleteSenders + deleteSenders
            }
            if (subView !is VideoBrowserSubView.PrivateFolder) {
                lockAndWipeVault()
            }
            refreshTrigger++
            if (movedCount > 0) {
                val msg = if (movedCount == 1) {
                    "Moved & encrypted in Private Folder"
                } else {
                    "Moved & encrypted $movedCount videos in Private Folder"
                }
                onShowMessage(msg)
            }
        }
    }

    val latestVaultAutoLockMode by androidx.compose.runtime.rememberUpdatedState(settings.vaultAutoLockMode)

    // Configurable Auto-Lock & Cache Wipe whenever user backgrounds/closes app or leaves Video Player
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val activeMode = latestVaultAutoLockMode
            when (event) {
                Lifecycle.Event.ON_DESTROY -> {
                    vaultBackgroundedAtMs = 0L
                    lockAndWipeVault()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    val suppressActive = deleteDialogInFlight &&
                        (System.currentTimeMillis() - deleteDialogLaunchTimeMs) < 10_000L
                    if (suppressActive) return@LifecycleEventObserver
                    if (activeMode == VaultAutoLockMode.IMMEDIATE &&
                        (vaultUnlocked || vaultManager.isUnlocked)
                    ) {
                        lockAndWipeVault()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val suppressActive = deleteDialogInFlight &&
                        (System.currentTimeMillis() - deleteDialogLaunchTimeMs) < 10_000L
                    if (suppressActive) {
                        // Consume suppression so leaving the app behind a dialog still auto-locks on next backgrounding
                        deleteDialogInFlight = false
                        return@LifecycleEventObserver
                    }
                    if (vaultUnlocked || vaultManager.isUnlocked) {
                        if (activeMode == VaultAutoLockMode.IMMEDIATE) {
                            vaultBackgroundedAtMs = 0L
                            lockAndWipeVault()
                        } else if (vaultBackgroundedAtMs == 0L) {
                            vaultBackgroundedAtMs = System.currentTimeMillis()
                        }
                    }
                }
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    val bgAt = vaultBackgroundedAtMs
                    if (bgAt > 0L) {
                        vaultBackgroundedAtMs = 0L
                        val elapsed = System.currentTimeMillis() - bgAt
                        if ((vaultUnlocked || vaultManager.isUnlocked) &&
                            elapsed >= activeMode.timeoutMs
                        ) {
                            lockAndWipeVault()
                            onShowMessage("Private Folder locked due to inactivity")
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Always lock and wipe RAM-decrypted entries when leaving VideoPlayerScreen completely
    DisposableEffect(Unit) {
        onDispose {
            lockAndWipeVault()
        }
    }

    // Auto-lock immediately if user navigates away from Private Folder subview
    LaunchedEffect(subView) {
        if (subView !is VideoBrowserSubView.PrivateFolder && (vaultUnlocked || vaultManager.isUnlocked)) {
            lockAndWipeVault()
        }
    }

    fun updateSettings(next: VideoPlayerSettings) {
        settings = next
        store.saveSettings(next)
    }

    fun hasVideoPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val full = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED
            val partial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
                    PackageManager.PERMISSION_GRANTED
            } else false
            full || partial
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    var permissionGranted by remember { mutableStateOf(hasVideoPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        permissionGranted = hasVideoPermission()
        if (permissionGranted) refreshTrigger++
    }

    // Request video permission cleanly on first open if not yet granted
    LaunchedEffect(Unit) {
        if (!permissionGranted) {
            val perms = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.READ_MEDIA_VIDEO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                    }
                } else {
                    add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
    }

    LaunchedEffect(permissionGranted, settings.showNomediaFiles, settings.showHiddenFiles, refreshTrigger) {
        if (!permissionGranted) return@LaunchedEffect
        isScanning = true
        allScannedVideos = VideoLibraryRepository.scanVideos(context, settings)
        recentKeys = store.loadRecentKeys()
        isScanning = false
    }

    LaunchedEffect(viewerPlaylist != null) {
        onFullscreenViewerChanged(viewerPlaylist != null)
    }

    BackHandler(enabled = showVaultGateModal) {
        showVaultGateModal = false
        pendingMoveVideos = null
        vaultAuthError = null
        lockAndWipeVault()
    }

    BackHandler(enabled = subView !is VideoBrowserSubView.Root && viewerPlaylist == null && !showVaultGateModal) {
        if (subView is VideoBrowserSubView.PrivateFolder) {
            lockAndWipeVault()
        }
        subView = when (subView) {
            is VideoBrowserSubView.PlaylistDetail -> VideoBrowserSubView.Playlists
            is VideoBrowserSubView.HiddenManager -> VideoBrowserSubView.Settings
            else -> VideoBrowserSubView.Root
        }
    }

    // Helper: sort lists according to settings
    fun sortFolders(list: List<VideoFolder>): List<VideoFolder> {
        val comparator = when (settings.sortField) {
            VideoSortField.NAME -> compareBy<VideoFolder> { (aliases[it.folderPath] ?: it.name).lowercase(Locale.ROOT) }
            VideoSortField.DATE -> compareBy<VideoFolder> { it.latestDateSec }
            VideoSortField.SIZE -> compareBy<VideoFolder> { it.totalSizeBytes }
            VideoSortField.DURATION -> compareBy<VideoFolder> { f -> f.videos.sumOf { it.durationMs } }
            VideoSortField.COUNT -> compareBy<VideoFolder> { it.videoCount }
        }
        return if (settings.sortAscending) list.sortedWith(comparator) else list.sortedWith(comparator.reversed())
    }

    fun sortVideos(list: List<LocalVideoItem>): List<LocalVideoItem> {
        val comparator = when (settings.sortField) {
            VideoSortField.NAME -> compareBy<LocalVideoItem> { (aliases[it.stableKey] ?: it.fileName).lowercase(Locale.ROOT) }
            VideoSortField.DATE -> compareBy<LocalVideoItem> { it.dateAddedSec }
            VideoSortField.SIZE -> compareBy<LocalVideoItem> { it.sizeBytes }
            VideoSortField.DURATION -> compareBy<LocalVideoItem> { it.durationMs }
            VideoSortField.COUNT -> compareBy<LocalVideoItem> { it.fileName.lowercase(Locale.ROOT) }
        }
        return if (settings.sortAscending) list.sortedWith(comparator) else list.sortedWith(comparator.reversed())
    }

    val allFoldersRaw = remember(allScannedVideos) { VideoLibraryRepository.groupIntoFolders(allScannedVideos) }
    val visibleFolders = remember(allFoldersRaw, hiddenFolders, privateFolders, filterScope, settings.sortField, settings.sortAscending, aliases) {
        val filtered = when (filterScope) {
            VideoFilterScope.HIDDEN -> allFoldersRaw.filter { it.folderPath in hiddenFolders }
            else -> allFoldersRaw.filter { it.folderPath !in hiddenFolders && it.folderPath !in privateFolders }
        }
        sortFolders(filtered)
    }
    val visibleVideosFlat = remember(allScannedVideos, hiddenFolders, privateFolders, hiddenVideos, privateVideos, settings.sortField, settings.sortAscending, aliases) {
        val filtered = allScannedVideos.filter {
            it.folderPath !in hiddenFolders &&
                it.folderPath !in privateFolders &&
                it.stableKey !in hiddenVideos &&
                it.stableKey !in privateVideos
        }
        sortVideos(filtered)
    }
    val privateVideosList = remember(allScannedVideos, privateFolders, privateVideos) {
        allScannedVideos.filter { it.folderPath in privateFolders || it.stableKey in privateVideos }
    }
    val recentlyAddedList = remember(allScannedVideos, hiddenFolders, privateFolders, hiddenVideos, privateVideos) {
        allScannedVideos
            .filter {
                it.folderPath !in hiddenFolders &&
                    it.folderPath !in privateFolders &&
                    it.stableKey !in hiddenVideos &&
                    it.stableKey !in privateVideos
            }
            .sortedByDescending { it.dateAddedSec }
            .take(60)
    }

    fun videosForSubView(target: VideoBrowserSubView): List<LocalVideoItem> = when (target) {
        is VideoBrowserSubView.FolderDetail -> {
            val folder = allFoldersRaw.firstOrNull { it.folderPath == target.folderPath }
            val raw = folder?.videos.orEmpty().filter { it.stableKey !in hiddenVideos }
            sortVideos(raw)
        }
        VideoBrowserSubView.PrivateFolder -> sortVideos(privateVideosList)
        VideoBrowserSubView.RecentlyAdded -> recentlyAddedList
        VideoBrowserSubView.AllVideos -> visibleVideosFlat
        is VideoBrowserSubView.PlaylistDetail -> {
            val pl = playlists.firstOrNull { it.id == target.playlistId }
            val map = allScannedVideos.associateBy { it.stableKey }
            pl?.videoKeys.orEmpty().mapNotNull { map[it] }
        }
        else -> emptyList()
    }

    val folderDetailVideos: List<LocalVideoItem> = remember(
        subView, allFoldersRaw, hiddenVideos, settings.sortField, settings.sortAscending, aliases
    ) {
        if (subView is VideoBrowserSubView.FolderDetail) videosForSubView(subView) else emptyList()
    }

    fun subViewDepth(target: VideoBrowserSubView): Int = when (target) {
        VideoBrowserSubView.Root -> 0
        VideoBrowserSubView.PrivateFolder,
        VideoBrowserSubView.RecentlyAdded,
        VideoBrowserSubView.AllVideos,
        VideoBrowserSubView.Playlists,
        VideoBrowserSubView.Settings -> 1
        is VideoBrowserSubView.FolderDetail,
        is VideoBrowserSubView.PlaylistDetail,
        VideoBrowserSubView.HiddenManager -> 2
    }

    // Main UI
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VideoSurfaceDark)
    ) {
        AnimatedContent(
            targetState = subView,
            transitionSpec = {
                GalaMotion.subviewSlideTransition(
                    forward = subViewDepth(targetState) >= subViewDepth(initialState)
                )
            },
            label = "videoSubViewTransition",
            modifier = Modifier.fillMaxSize()
        ) { sv ->
            val animatedVideosForSubView = remember(
                sv, allFoldersRaw, privateVideosList, recentlyAddedList, visibleVideosFlat,
                playlists, hiddenVideos, privateVideos, settings.sortField, settings.sortAscending, aliases
            ) {
                videosForSubView(sv)
            }
        when (sv) {
            VideoBrowserSubView.Settings -> {
                VideoPlayerSettingsView(
                    settings = settings,
                    hiddenFolderCount = hiddenFolders.size,
                    contentPadding = contentPadding,
                    onBack = { subView = VideoBrowserSubView.Root },
                    onUpdateSettings = ::updateSettings,
                    onOpenHiddenManager = { subView = VideoBrowserSubView.HiddenManager }
                )
            }

            VideoBrowserSubView.HiddenManager -> {
                HiddenFoldersManagerView(
                    hiddenFolders = hiddenFolders,
                    allFolders = allFoldersRaw,
                    contentPadding = contentPadding,
                    onBack = { subView = VideoBrowserSubView.Settings },
                    onUnhideFolder = { path ->
                        val next = hiddenFolders - path
                        hiddenFolders = next
                        store.saveHiddenFolders(next)
                    }
                )
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    // Header Bar
                    if (sv is VideoBrowserSubView.Root) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(R.drawable.gala_video_logo_v),
                                contentDescription = "GALA Video Player",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "GALA",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 24.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            AnimatedDownloadProgressIconButton(
                                isDownloading = activeVideoTask != null,
                                progress = activeVideoTask?.progress ?: 0f,
                                completedCount = completedVideoCount,
                                onClick = {
                                    if (videoShareTasks.isNotEmpty()) {
                                        showVideoDownloadStrip = !showVideoDownloadStrip
                                    } else {
                                        onShowMessage("No video downloads yet — share any YouTube, Instagram, or Facebook link to Gala Player")
                                    }
                                },
                                testTag = "video_download_progress_btn"
                            )
                            IconButton(
                                onClick = { refreshTrigger++ },
                                modifier = Modifier.testTag("video_refresh_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh videos",
                                    tint = Color.White.copy(alpha = 0.84f)
                                )
                            }
                            IconButton(
                                onClick = { subView = VideoBrowserSubView.Settings },
                                modifier = Modifier.testTag("video_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Video Player Settings",
                                    tint = Color.White
                                )
                            }
                        }

                        // Live video download progress bar with speed & ETA
                        if (videoShareTasks.isNotEmpty() && (showVideoDownloadStrip || activeVideoTask != null)) {
                            ActiveShareDownloadsStrip(
                                tasks = videoShareTasks,
                                onDismissTask = { id -> shareDownloadManager?.dismissTask(id) },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }

                        // Scrollable quick-action pill row matching Screenshot 1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VideoQuickChip(
                                icon = Icons.Rounded.FolderSpecial,
                                iconTint = Color(0xFF9CA3AF),
                                label = "Private Folder",
                                onClick = { subView = VideoBrowserSubView.PrivateFolder }
                            )
                            VideoQuickChip(
                                icon = Icons.Rounded.History,
                                iconTint = Color(0xFF2DD4BF),
                                label = "Recently Added",
                                onClick = { subView = VideoBrowserSubView.RecentlyAdded }
                            )
                            VideoQuickChip(
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                iconTint = Color(0xFFF43F5E),
                                label = "Playlists",
                                onClick = { subView = VideoBrowserSubView.Playlists }
                            )
                            VideoQuickChip(
                                icon = Icons.Rounded.PlayCircleOutline,
                                iconTint = Color(0xFFF59E0B),
                                label = "All Videos",
                                onClick = { subView = VideoBrowserSubView.AllVideos }
                            )
                        }
                    } else {
                        val headerTitle = when (sv) {
                            is VideoBrowserSubView.FolderDetail -> aliases[sv.folderPath] ?: sv.fallbackTitle
                            VideoBrowserSubView.PrivateFolder -> "Private Folder"
                            VideoBrowserSubView.RecentlyAdded -> "Recently Added"
                            VideoBrowserSubView.AllVideos -> "All Videos"
                            VideoBrowserSubView.Playlists -> "Playlists"
                            is VideoBrowserSubView.PlaylistDetail -> playlists.firstOrNull { it.id == sv.playlistId }?.name ?: "Playlist"
                            else -> "GALA"
                        }
                        val subCountText = when (sv) {
                            VideoBrowserSubView.Playlists -> "${playlists.size} playlists"
                            VideoBrowserSubView.PrivateFolder -> if (!vaultUnlocked) "Encrypted · Locked" else "${vaultEntries.size} ${if (vaultEntries.size == 1) "video" else "videos"}"
                            else -> {
                                val c = animatedVideosForSubView.size
                                if (c == 1) "1 video" else "$c videos"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    subView = if (sv is VideoBrowserSubView.PlaylistDetail) {
                                        VideoBrowserSubView.Playlists
                                    } else {
                                        VideoBrowserSubView.Root
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subCountText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VideoMutedText
                                )
                            }
                            if (sv is VideoBrowserSubView.Playlists) {
                                IconButton(onClick = { showCreatePlaylistDialog = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "New playlist", tint = Color.White)
                                }
                            } else if (sv is VideoBrowserSubView.PrivateFolder) {
                                if (vaultUnlocked) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            lockAndWipeVault()
                                            onShowMessage("Private Folder locked")
                                        },
                                        modifier = Modifier.testTag("vault_quick_lock_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Lock Private Folder",
                                            tint = Color(0xFF00E5FF)
                                        )
                                    }
                                }
                            } else {
                                IconButton(onClick = {
                                    updateSettings(settings.copy(isGridLayout = !settings.isGridLayout))
                                }) {
                                    Icon(
                                        imageVector = if (settings.isGridLayout) Icons.AutoMirrored.Rounded.FormatListBulleted else Icons.Rounded.GridView,
                                        contentDescription = "Toggle layout",
                                        tint = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            IconButton(onClick = { subView = VideoBrowserSubView.Settings }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                            }
                        }
                    }

                    // Active background video audio pill (if user chose "Play in background")
                    BackgroundVideoAudioHolder.activeVideoTitle?.let { bgTitle ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VideoAccentBlue.copy(alpha = 0.18f),
                            border = BorderStroke(0.8.dp, VideoAccentBlue.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = VideoAccentBlue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "BG Audio: $bgTitle",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    BackgroundVideoAudioHolder.stop()
                                }) {
                                    Text("Stop", color = VideoAccentBlue, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Filter / View / Sort toolbar row (shown on Root)
                    if (sv is VideoBrowserSubView.Root) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showFilterDropdown = true }
                                        .padding(vertical = 6.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = filterScope.label,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = Color.White
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Filter scope",
                                        tint = VideoMutedText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showFilterDropdown,
                                    onDismissRequest = { showFilterDropdown = false },
                                    containerColor = VideoSheetBg
                                ) {
                                    VideoFilterScope.entries.forEach { sc ->
                                        DropdownMenuItem(
                                            text = { Text(sc.label, color = Color.White) },
                                            leadingIcon = {
                                                if (filterScope == sc) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = VideoAccentBlue)
                                                }
                                            },
                                            onClick = {
                                                filterScope = sc
                                                showFilterDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            IconButton(
                                onClick = {
                                    updateSettings(settings.copy(isGridLayout = !settings.isGridLayout))
                                }
                            ) {
                                Icon(
                                    imageVector = if (settings.isGridLayout) Icons.AutoMirrored.Rounded.FormatListBulleted else Icons.Rounded.GridView,
                                    contentDescription = "Switch list/grid",
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(Color.White.copy(alpha = 0.16f))
                            )
                            Box {
                                IconButton(onClick = { showSortDropdown = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapVert,
                                        contentDescription = "Sort videos",
                                        tint = Color.White.copy(alpha = 0.78f),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSortDropdown,
                                    onDismissRequest = { showSortDropdown = false },
                                    containerColor = VideoSheetBg
                                ) {
                                    VideoSortField.entries.forEach { field ->
                                        val isCurrent = settings.sortField == field
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = field.label + if (isCurrent) {
                                                        if (settings.sortAscending) " ↑" else " ↓"
                                                    } else "",
                                                    color = if (isCurrent) VideoAccentBlue else Color.White,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                val nextAsc = if (isCurrent) !settings.sortAscending else true
                                                updateSettings(settings.copy(sortField = field, sortAscending = nextAsc))
                                                showSortDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Body Content
                    val bottomPad = contentPadding.calculateBottomPadding() + 16.dp
                    when {
                        sv is VideoBrowserSubView.PrivateFolder -> {
                            if (!vaultUnlocked) {
                                PrivateVaultLockScreen(
                                    isSetupMode = !vaultConfigured,
                                    encryptedFileCount = vaultFileCount,
                                    errorMessage = vaultAuthError,
                                    isBusy = vaultAuthBusy,
                                    cooldownRemainingMs = vaultCooldownRemainingMs,
                                    onSetupConfirm = { pw ->
                                        vaultAuthBusy = true
                                        vaultAuthError = null
                                        scope.launch {
                                            val ok = vaultManager.setupPassword(pw.toCharArray())
                                            vaultAuthBusy = false
                                            if (ok) {
                                                store.clearVaultFailures()
                                                vaultLockoutUntilMs = 0L
                                                vaultConfigured = true
                                                vaultUnlocked = true
                                                vaultEntries = vaultManager.getCurrentEntries()
                                            } else {
                                                vaultAuthError = "Could not create vault lock."
                                            }
                                        }
                                    },
                                    onUnlockAttempt = { pw ->
                                        val now = System.currentTimeMillis()
                                        if (VaultCooldownPolicy.remainingCooldownMs(vaultLockoutUntilMs, now) > 0L) {
                                            vaultNowMs = now
                                            return@PrivateVaultLockScreen
                                        }
                                        vaultAuthBusy = true
                                        vaultAuthError = null
                                        scope.launch {
                                            val unlocked = vaultManager.unlock(pw.toCharArray())
                                            vaultAuthBusy = false
                                            if (unlocked != null) {
                                                store.clearVaultFailures()
                                                vaultLockoutUntilMs = 0L
                                                vaultUnlocked = true
                                                vaultEntries = unlocked
                                            } else {
                                                val until = store.recordVaultFailedAttempt()
                                                vaultLockoutUntilMs = until
                                                vaultNowMs = System.currentTimeMillis()
                                                val left = (VaultCooldownPolicy.FAILURE_THRESHOLD - store.getVaultFailedAttempts()).coerceAtLeast(0)
                                                vaultAuthError = if (until > 0L) {
                                                    "Too many attempts. Vault temporarily locked."
                                                } else {
                                                    "Incorrect password ($left ${if (left == 1) "try" else "tries"} before cooldown)."
                                                }
                                            }
                                        }
                                    },
                                    onCancel = {
                                        lockAndWipeVault()
                                        subView = VideoBrowserSubView.Root
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                PrivateVaultContent(
                                    entries = vaultEntries,
                                    contentPadding = contentPadding,
                                    autoLockMode = settings.vaultAutoLockMode,
                                    onChangeAutoLockMode = { mode ->
                                        updateSettings(settings.copy(vaultAutoLockMode = mode))
                                    },
                                    onPlayEntry = { entry ->
                                        val pl = vaultEntries.map { it.toLocalVideoItem() }
                                        val idx = vaultEntries.indexOfFirst { it.vaultId == entry.vaultId }.coerceAtLeast(0)
                                        viewerPlaylist = pl
                                        viewerStartIndex = idx
                                    },
                                    onRestoreEntry = { entry ->
                                        scope.launch {
                                            vaultOpTitle = "Decrypting & Restoring"
                                            vaultOpSubtitle = "Restoring ${entry.originalFileName}..."
                                            vaultOpProgress = 0f
                                            val res = vaultManager.restoreFromVault(entry) { p ->
                                                vaultOpProgress = p
                                            }
                                            vaultOpTitle = null
                                            vaultOpProgress = 0f
                                            res.onSuccess { dest ->
                                                vaultEntries = vaultManager.getCurrentEntries()
                                                refreshTrigger++
                                                onShowMessage("Restored to $dest")
                                            }.onFailure { err ->
                                                onShowMessage("Restore failed: ${err.message ?: "error"}")
                                            }
                                        }
                                    },
                                    onDeleteEntry = { entry ->
                                        vaultDeleteConfirmEntry = entry
                                    },
                                    onLockNow = {
                                        lockAndWipeVault()
                                        subView = VideoBrowserSubView.Root
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        !permissionGranted -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 28.dp, vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VideoLibrary,
                                        contentDescription = null,
                                        tint = VideoAccentBlue,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = "Allow video access",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Grant access so GALA Video Player can show your saved folders, thumbnails, and full filenames offline.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VideoMutedText
                                    )
                                    Button(
                                        onClick = {
                                            val perms = buildList {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    add(Manifest.permission.READ_MEDIA_VIDEO)
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                        add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                                                    }
                                                } else {
                                                    add(Manifest.permission.READ_EXTERNAL_STORAGE)
                                                }
                                            }.toTypedArray()
                                            permissionLauncher.launch(perms)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = VideoAccentBlue)
                                    ) {
                                        Text("Allow Videos", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        isScanning && allScannedVideos.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = VideoAccentBlue)
                            }
                        }

                        sv is VideoBrowserSubView.Playlists -> {
                            if (playlists.isEmpty()) {
                                EmptyVideoPlaceholder(
                                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    title = "No video playlists yet",
                                    subtitle = "Tap + to create a playlist or use \"Add to playlist\" on any folder or video.",
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    contentPadding = PaddingValues(bottom = bottomPad, top = 4.dp)
                                ) {
                                    items(playlists, key = { it.id }) { pl ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { subView = VideoBrowserSubView.PlaylistDetail(pl.id) }
                                                .padding(horizontal = 18.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFFF43F5E).copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color(0xFFF43F5E), modifier = Modifier.size(28.dp))
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(pl.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    if (pl.videoKeys.size == 1) "1 video" else "${pl.videoKeys.size} videos",
                                                    color = VideoMutedText,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                            IconButton(onClick = {
                                                val next = playlists.filterNot { it.id == pl.id }
                                                playlists = next
                                                store.savePlaylists(next)
                                                onShowMessage("Deleted playlist ${pl.name}")
                                            }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = VideoMutedText, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        sv is VideoBrowserSubView.Root && filterScope != VideoFilterScope.ALL_VIDEOS -> {
                            if (visibleFolders.isEmpty()) {
                                EmptyVideoPlaceholder(
                                    icon = Icons.Rounded.FolderOpen,
                                    title = if (filterScope == VideoFilterScope.HIDDEN) "No hidden folders" else "No videos found",
                                    subtitle = if (filterScope == VideoFilterScope.HIDDEN) {
                                        "Folders you hide appear here."
                                    } else {
                                        "Save videos to your device or enable hidden/.nomedia scanning in Settings."
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else if (settings.isGridLayout) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = bottomPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.fillMaxWidth().weight(1f)
                                ) {
                                    itemsIndexed(visibleFolders, key = { _, f -> f.folderPath }) { _, folder ->
                                        val displayName = aliases[folder.folderPath] ?: folder.name
                                        VideoFolderGridCard(
                                            folder = folder,
                                            displayName = displayName,
                                            onClick = {
                                                subView = VideoBrowserSubView.FolderDetail(folder.folderPath, displayName)
                                            },
                                            onMoreClick = {
                                                activeSheetTarget = VideoSheetTarget.FolderTarget(
                                                    folder = folder,
                                                    isHidden = folder.folderPath in hiddenFolders,
                                                    isPrivate = folder.folderPath in privateFolders
                                                )
                                            }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    contentPadding = PaddingValues(bottom = bottomPad, top = 2.dp)
                                ) {
                                    items(visibleFolders, key = { it.folderPath }) { folder ->
                                        val displayName = aliases[folder.folderPath] ?: folder.name
                                        VideoFolderListRow(
                                            folder = folder,
                                            displayName = displayName,
                                            onClick = {
                                                subView = VideoBrowserSubView.FolderDetail(folder.folderPath, displayName)
                                            },
                                            onMoreClick = {
                                                activeSheetTarget = VideoSheetTarget.FolderTarget(
                                                    folder = folder,
                                                    isHidden = folder.folderPath in hiddenFolders,
                                                    isPrivate = folder.folderPath in privateFolders
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            val listToDisplay = if (sv is VideoBrowserSubView.Root) visibleVideosFlat else animatedVideosForSubView
                            if (listToDisplay.isEmpty()) {
                                EmptyVideoPlaceholder(
                                    icon = Icons.Rounded.SmartDisplay,
                                    title = "No videos here",
                                    subtitle = "Videos in this section will appear with their thumbnail and full filename.",
                                    modifier = Modifier.weight(1f)
                                )
                            } else if (settings.isGridLayout) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = bottomPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.fillMaxWidth().weight(1f)
                                ) {
                                    itemsIndexed(listToDisplay, key = { _, v -> v.stableKey }) { idx, video ->
                                        val shownName = aliases[video.stableKey] ?: video.fileName
                                        VideoItemGridCard(
                                            video = video,
                                            fullDisplayName = shownName,
                                            onClick = {
                                                viewerPlaylist = listToDisplay
                                                viewerStartIndex = idx
                                            },
                                            onMoreClick = {
                                                activeSheetTarget = VideoSheetTarget.VideoTarget(
                                                    video = video,
                                                    isHidden = video.stableKey in hiddenVideos,
                                                    isPrivate = video.stableKey in privateVideos || video.folderPath in privateFolders
                                                )
                                            }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad)
                                ) {
                                    itemsIndexed(listToDisplay, key = { _, v -> v.stableKey }) { idx, video ->
                                        val shownName = aliases[video.stableKey] ?: video.fileName
                                        VideoItemListRow(
                                            video = video,
                                            fullDisplayName = shownName,
                                            onClick = {
                                                viewerPlaylist = listToDisplay
                                                viewerStartIndex = idx
                                            },
                                            onMoreClick = {
                                                activeSheetTarget = VideoSheetTarget.VideoTarget(
                                                    video = video,
                                                    isHidden = video.stableKey in hiddenVideos,
                                                    isPrivate = video.stableKey in privateVideos || video.folderPath in privateFolders
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Floating play button (if enabled, videos exist, and NOT inside Private Folder)
        val hasLibraryVideos = visibleVideosFlat.isNotEmpty()
        if (settings.showFloatingPlayButton && hasLibraryVideos && subView !is VideoBrowserSubView.Settings && subView !is VideoBrowserSubView.HiddenManager && subView !is VideoBrowserSubView.PrivateFolder && viewerPlaylist == null) {
            Surface(
                shape = CircleShape,
                color = atm.primary.takeIf { it != Color.Transparent } ?: VideoAccentBlue,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = contentPadding.calculateBottomPadding() + 18.dp)
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable {
                        val lastKey = recentKeys.firstOrNull()
                        val pool = if (subView is VideoBrowserSubView.FolderDetail) folderDetailVideos else visibleVideosFlat
                        val idx = pool.indexOfFirst { it.stableKey == lastKey }.coerceAtLeast(0)
                        if (pool.isNotEmpty()) {
                            viewerPlaylist = pool
                            viewerStartIndex = idx
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Resume last video",
                        tint = Color(0xFF06080C),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // Fullscreen Built-in Video Player Viewer
        AnimatedVisibility(
            visible = viewerPlaylist != null,
            enter = GalaMotion.viewerFadeEnter(),
            exit = GalaMotion.viewerFadeExit()
        ) {
            (viewerPlaylist ?: lastViewerPlaylist)?.let { pl ->
                VideoPlayerViewerOverlay(
                    playlist = pl,
                    initialIndex = if (viewerPlaylist != null) viewerStartIndex else lastViewerStartIndex,
                    settings = settings,
                    store = store,
                    onUpdateSettings = ::updateSettings,
                    onPauseMusicPlayer = onPauseMusicPlayer,
                    onShowMessage = onShowMessage,
                    onClose = {
                        viewerPlaylist = null
                        recentKeys = store.loadRecentKeys()
                    },
                    vaultManager = vaultManager,
                    isClosing = viewerPlaylist == null
                )
            }
        }
    }

    // Actions Bottom Sheet (Screenshot 2)
    activeSheetTarget?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetTitle = when (target) {
            is VideoSheetTarget.FolderTarget -> aliases[target.folder.folderPath] ?: target.folder.name
            is VideoSheetTarget.VideoTarget -> aliases[target.video.stableKey] ?: target.video.fileName
        }
        val isPrivate = when (target) {
            is VideoSheetTarget.FolderTarget -> target.isPrivate
            is VideoSheetTarget.VideoTarget -> target.isPrivate
        }
        val isHidden = when (target) {
            is VideoSheetTarget.FolderTarget -> target.isHidden
            is VideoSheetTarget.VideoTarget -> target.isHidden
        }

        ModalBottomSheet(
            onDismissRequest = { activeSheetTarget = null },
            sheetState = sheetState,
            containerColor = VideoSheetBg,
            contentColor = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sheetTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        propertiesTarget = target
                        activeSheetTarget = null
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Properties",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                SheetMenuRow(
                    icon = Icons.Rounded.FolderSpecial,
                    label = if (isPrivate) "Remove from Private Folder" else "Move to Private Folder",
                    onClick = {
                        if (isPrivate) {
                            when (target) {
                                is VideoSheetTarget.FolderTarget -> {
                                    val next = privateFolders - target.folder.folderPath
                                    privateFolders = next
                                    store.savePrivateFolders(next)
                                }
                                is VideoSheetTarget.VideoTarget -> {
                                    val next = privateVideos - target.video.stableKey
                                    privateVideos = next
                                    store.savePrivateVideos(next)
                                }
                            }
                            onShowMessage("Removed from Private Folder")
                            activeSheetTarget = null
                        } else {
                            val targets = when (target) {
                                is VideoSheetTarget.FolderTarget -> target.folder.videos
                                is VideoSheetTarget.VideoTarget -> listOf(target.video)
                            }
                            activeSheetTarget = null
                            if (targets.isEmpty()) {
                                onShowMessage("No videos to encrypt.")
                            } else if (vaultUnlocked) {
                                executeMoveToVault(targets)
                            } else {
                                pendingMoveVideos = targets
                                vaultAuthError = null
                                showVaultGateModal = true
                            }
                        }
                    }
                )
                SheetMenuRow(
                    icon = Icons.Rounded.Headphones,
                    label = "Play in background",
                    onClick = {
                        val firstVideo = when (target) {
                            is VideoSheetTarget.FolderTarget -> target.folder.videos.firstOrNull()
                            is VideoSheetTarget.VideoTarget -> target.video
                        }
                        if (firstVideo != null) {
                            onPauseMusicPlayer()
                            BackgroundVideoAudioHolder.start(context, firstVideo, store.getPosition(firstVideo.stableKey))
                            onShowMessage("Playing ${firstVideo.fileName} in background")
                        }
                        activeSheetTarget = null
                    }
                )
                SheetMenuRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Add to playlist",
                    onClick = {
                        when (target) {
                            is VideoSheetTarget.FolderTarget -> addToPlaylistFolder = target.folder
                            is VideoSheetTarget.VideoTarget -> addToPlaylistVideo = target.video
                        }
                        activeSheetTarget = null
                    }
                )
                SheetMenuRow(
                    icon = Icons.Rounded.Edit,
                    label = "Rename",
                    onClick = {
                        renameTarget = target
                        activeSheetTarget = null
                    }
                )
                SheetMenuRow(
                    icon = if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    label = if (isHidden) "Unhide" else "Hide",
                    onClick = {
                        when (target) {
                            is VideoSheetTarget.FolderTarget -> {
                                val next = if (isHidden) hiddenFolders - target.folder.folderPath else hiddenFolders + target.folder.folderPath
                                hiddenFolders = next
                                store.saveHiddenFolders(next)
                            }
                            is VideoSheetTarget.VideoTarget -> {
                                val next = if (isHidden) hiddenVideos - target.video.stableKey else hiddenVideos + target.video.stableKey
                                hiddenVideos = next
                                store.saveHiddenVideos(next)
                            }
                        }
                        onShowMessage(if (isHidden) "Unhidden" else "Hidden")
                        activeSheetTarget = null
                    }
                )
                SheetMenuRow(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = {
                        when (target) {
                            is VideoSheetTarget.FolderTarget -> VideoLibraryRepository.shareFolder(context, target.folder)
                            is VideoSheetTarget.VideoTarget -> VideoLibraryRepository.shareVideo(context, target.video)
                        }
                        activeSheetTarget = null
                    }
                )
                SheetMenuRow(
                    icon = Icons.Rounded.Delete,
                    label = "Delete",
                    onClick = {
                        deleteTarget = target
                        activeSheetTarget = null
                    }
                )
            }
        }
    }

    // Properties Dialog (Screenshot 3)
    propertiesTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { propertiesTarget = null },
            containerColor = VideoSheetBg,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Properties",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (target) {
                        is VideoSheetTarget.FolderTarget -> {
                            PropertyRow("Name", aliases[target.folder.folderPath] ?: target.folder.name)
                            PropertyRow("Location", target.folder.folderPath)
                            PropertyRow("Date", VideoFormatUtils.formatFullDate(target.folder.latestDateSec))
                            PropertyRow("Size", VideoFormatUtils.formatSize(target.folder.totalSizeBytes))
                            PropertyRow("Files", target.folder.displayCountLabel)
                        }
                        is VideoSheetTarget.VideoTarget -> {
                            PropertyRow("Name", aliases[target.video.stableKey] ?: target.video.fileName)
                            PropertyRow("Location", target.video.fullPath.ifBlank { target.video.folderPath })
                            PropertyRow("Date", VideoFormatUtils.formatFullDate(target.video.dateAddedSec))
                            PropertyRow("Size", VideoFormatUtils.formatSize(target.video.sizeBytes))
                            PropertyRow("Duration", VideoFormatUtils.formatDuration(target.video.durationMs))
                            if (target.video.width > 0 && target.video.height > 0) {
                                PropertyRow("Resolution", "${target.video.width} × ${target.video.height}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { propertiesTarget = null },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = VideoAccentBlue, contentColor = Color.White)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp))
                }
            }
        )
    }

    // Rename Dialog (display alias persisted locally)
    renameTarget?.let { target ->
        val key = when (target) {
            is VideoSheetTarget.FolderTarget -> target.folder.folderPath
            is VideoSheetTarget.VideoTarget -> target.video.stableKey
        }
        val initialName = when (target) {
            is VideoSheetTarget.FolderTarget -> aliases[key] ?: target.folder.name
            is VideoSheetTarget.VideoTarget -> aliases[key] ?: target.video.fileName
        }
        var text by remember(key) { mutableStateOf(initialName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = VideoSheetBg,
            title = { Text("Rename", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = false,
                    maxLines = 3,
                    label = { Text("Display name") }
                )
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = VideoMutedText) }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isNotBlank()) {
                        val next = aliases.toMutableMap().apply { put(key, trimmed) }
                        aliases = next
                        store.saveAliases(next)
                    }
                    renameTarget = null
                }) { Text("Save", color = VideoAccentBlue, fontWeight = FontWeight.Bold) }
            }
        )
    }

    // Delete confirmation
    deleteTarget?.let { target ->
        val label = when (target) {
            is VideoSheetTarget.FolderTarget -> "${target.folder.name} (${target.folder.displayCountLabel})"
            is VideoSheetTarget.VideoTarget -> target.video.fileName
        }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = VideoSheetBg,
            title = { Text("Delete?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"$label\" from device storage?", color = VideoMutedText) },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = VideoMutedText) }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        when (target) {
                            is VideoSheetTarget.VideoTarget -> {
                                val (deleted, intentSender) = VideoLibraryRepository.deleteVideoWithResult(context, target.video)
                                when {
                                    deleted -> {
                                        store.removeVideoKeyFromAllStores(target.video.stableKey)
                                        reloadMetadataFromStore()
                                        onShowMessage("Deleted")
                                        refreshTrigger++
                                    }
                                    intentSender != null -> {
                                        pendingDeletedVideoKeys = pendingDeletedVideoKeys + target.video.stableKey
                                        pendingDeleteSenders = pendingDeleteSenders + intentSender
                                    }
                                    else -> {
                                        onShowMessage("Could not delete (system permission required on Android 11+)")
                                    }
                                }
                            }
                            is VideoSheetTarget.FolderTarget -> {
                                val videos = target.folder.videos
                                val batchSender = VideoLibraryRepository.createBatchDeleteIntentSender(context, videos)
                                if (batchSender != null) {
                                    pendingDeletedVideoKeys = pendingDeletedVideoKeys + videos.map { it.stableKey }
                                    pendingDeleteSenders = pendingDeleteSenders + batchSender
                                } else {
                                    var deletedCount = 0
                                    val senders = ArrayList<IntentSender>()
                                    val pendingKeys = ArrayList<String>()
                                    for (v in videos) {
                                        val (ok, sender) = VideoLibraryRepository.deleteVideoWithResult(context, v)
                                        if (ok) {
                                            deletedCount++
                                            store.removeVideoKeyFromAllStores(v.stableKey)
                                        } else if (sender != null) {
                                            pendingKeys.add(v.stableKey)
                                            senders.add(sender)
                                        }
                                    }
                                    if (deletedCount > 0) {
                                        reloadMetadataFromStore()
                                        refreshTrigger++
                                    }
                                    if (senders.isNotEmpty()) {
                                        pendingDeletedVideoKeys = pendingDeletedVideoKeys + pendingKeys
                                        pendingDeleteSenders = pendingDeleteSenders + senders
                                    } else {
                                        onShowMessage(
                                            if (deletedCount == videos.size) "Deleted"
                                            else "Could not delete (system permission required on Android 11+)"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }) { Text("Delete", color = Color(0xFFFF6B81), fontWeight = FontWeight.Bold) }
            }
        )
    }

    // Add to Playlist Dialog
    if (addToPlaylistVideo != null || addToPlaylistFolder != null) {
        val keysToAdd = addToPlaylistVideo?.let { listOf(it.stableKey) }
            ?: addToPlaylistFolder?.videos?.map { it.stableKey }.orEmpty()
        AlertDialog(
            onDismissRequest = {
                addToPlaylistVideo = null
                addToPlaylistFolder = null
            },
            containerColor = VideoSheetBg,
            title = { Text("Add to playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val updated = playlists.map {
                                        if (it.id == pl.id) it.copy(videoKeys = (it.videoKeys + keysToAdd).distinct()) else it
                                    }
                                    playlists = updated
                                    store.savePlaylists(updated)
                                    onShowMessage("Added to ${pl.name}")
                                    addToPlaylistVideo = null
                                    addToPlaylistFolder = null
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlaylistAddCheck, contentDescription = null, tint = Color(0xFFF43F5E))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(pl.name, color = Color.White, modifier = Modifier.weight(1f))
                            Text("${pl.videoKeys.size}", color = VideoMutedText, fontSize = 12.sp)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showCreatePlaylistDialog = true
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = VideoAccentBlue)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Create new playlist", color = VideoAccentBlue, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    addToPlaylistVideo = null
                    addToPlaylistFolder = null
                }) { Text("Close", color = VideoMutedText) }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = VideoSheetBg,
            title = { Text("New Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Playlist name") }
                )
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("Cancel", color = VideoMutedText) }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotBlank()) {
                        val initialKeys = addToPlaylistVideo?.let { listOf(it.stableKey) }
                            ?: addToPlaylistFolder?.videos?.map { it.stableKey }.orEmpty()
                        val created = VideoPlaylist(UUID.randomUUID().toString(), trimmed, initialKeys.distinct())
                        val next = playlists + created
                        playlists = next
                        store.savePlaylists(next)
                        onShowMessage("Created \"$trimmed\"")
                    }
                    showCreatePlaylistDialog = false
                    addToPlaylistVideo = null
                    addToPlaylistFolder = null
                }) { Text("Create", color = VideoAccentBlue, fontWeight = FontWeight.Bold) }
            }
        )
    }

    // Password / Setup gate overlay when tapping "Move to Private Folder" while locked
    if (showVaultGateModal && pendingMoveVideos != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.86f))
        ) {
            PrivateVaultLockScreen(
                isSetupMode = !vaultConfigured,
                encryptedFileCount = vaultFileCount,
                errorMessage = vaultAuthError,
                isBusy = vaultAuthBusy,
                cooldownRemainingMs = vaultCooldownRemainingMs,
                onSetupConfirm = { pw ->
                    vaultAuthBusy = true
                    vaultAuthError = null
                    scope.launch {
                        val ok = vaultManager.setupPassword(pw.toCharArray())
                        vaultAuthBusy = false
                        if (ok) {
                            store.clearVaultFailures()
                            vaultLockoutUntilMs = 0L
                            vaultConfigured = true
                            val targets = pendingMoveVideos.orEmpty()
                            showVaultGateModal = false
                            pendingMoveVideos = null
                            executeMoveToVault(targets)
                        } else {
                            vaultAuthError = "Could not create vault lock."
                        }
                    }
                },
                onUnlockAttempt = { pw ->
                    val now = System.currentTimeMillis()
                    if (VaultCooldownPolicy.remainingCooldownMs(vaultLockoutUntilMs, now) > 0L) {
                        vaultNowMs = now
                        return@PrivateVaultLockScreen
                    }
                    vaultAuthBusy = true
                    vaultAuthError = null
                    scope.launch {
                        val unlocked = vaultManager.unlock(pw.toCharArray())
                        vaultAuthBusy = false
                        if (unlocked != null) {
                            store.clearVaultFailures()
                            vaultLockoutUntilMs = 0L
                            val targets = pendingMoveVideos.orEmpty()
                            showVaultGateModal = false
                            pendingMoveVideos = null
                            executeMoveToVault(targets)
                        } else {
                            val until = store.recordVaultFailedAttempt()
                            vaultLockoutUntilMs = until
                            vaultNowMs = System.currentTimeMillis()
                            val left = (VaultCooldownPolicy.FAILURE_THRESHOLD - store.getVaultFailedAttempts()).coerceAtLeast(0)
                            vaultAuthError = if (until > 0L) {
                                "Too many attempts. Vault temporarily locked."
                            } else {
                                "Incorrect password ($left ${if (left == 1) "try" else "tries"} before cooldown)."
                            }
                        }
                    }
                },
                onCancel = {
                    showVaultGateModal = false
                    pendingMoveVideos = null
                    vaultAuthError = null
                    lockAndWipeVault()
                }
            )
        }
    }

    // Encryption / Decryption progress modal
    vaultOpTitle?.let { opTitle ->
        VaultOperationProgressDialog(
            title = opTitle,
            subtitle = vaultOpSubtitle,
            progress = vaultOpProgress
        )
    }

    // Permanent vault deletion confirmation
    vaultDeleteConfirmEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { vaultDeleteConfirmEntry = null },
            containerColor = VideoSheetBg,
            title = { Text("Delete permanently?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${entry.originalFileName}\" will be permanently erased from your Private Folder. This cannot be undone.",
                    color = VideoMutedText
                )
            },
            dismissButton = {
                TextButton(onClick = { vaultDeleteConfirmEntry = null }) {
                    Text("Cancel", color = VideoMutedText)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = entry
                    vaultDeleteConfirmEntry = null
                    scope.launch {
                        val ok = vaultManager.deleteFromVault(target)
                        vaultEntries = vaultManager.getCurrentEntries()
                        onShowMessage(if (ok) "Deleted permanently" else "Could not delete file")
                    }
                }) {
                    Text("Delete", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun VideoQuickChip(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = VideoPillFill,
        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VideoFolderListRow(
    folder: VideoFolder,
    displayName: String,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = VideoFolderIconGray,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = folder.displayCountLabel,
                color = VideoMutedText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp)
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Folder options",
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun VideoFolderGridCard(
    folder: VideoFolder,
    displayName: String,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = VideoPillFill,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = VideoFolderIconGray,
                    modifier = Modifier.size(44.dp)
                )
                IconButton(onClick = onMoreClick, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(displayName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(folder.displayCountLabel, color = VideoMutedText, fontSize = 12.sp)
        }
    }
}

@Composable
private fun VideoThumbnailBox(
    video: LocalVideoItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = video.stableKey) {
        value = VideoLibraryRepository.loadThumbnail(context, video)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1F242D)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = video.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.SmartDisplay,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.size(28.dp)
            )
        }
        if (video.durationMs > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.74f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = VideoFormatUtils.formatDuration(video.durationMs),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Inside-folder video row showing a rounded video thumbnail + FULL filename with extension
 * (e.g. `Screenrecording_20261101_173334_com.pubg.imobile.mp4`) wrapped up to 4 lines.
 */
@Composable
private fun VideoItemListRow(
    video: LocalVideoItem,
    fullDisplayName: String,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoThumbnailBox(
            video = video,
            modifier = Modifier
                .width(114.dp)
                .height(66.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fullDisplayName,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp
                ),
                maxLines = 4,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            val meta = listOfNotNull(
                VideoFormatUtils.formatSize(video.sizeBytes),
                video.displayResolution.takeIf { it.isNotBlank() },
                VideoFormatUtils.formatShortDate(video.dateAddedSec).takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            Text(
                text = meta,
                color = VideoMutedText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Video options",
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun VideoItemGridCard(
    video: LocalVideoItem,
    fullDisplayName: String,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        VideoThumbnailBox(
            video = video,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = fullDisplayName,
                color = Color.White,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp
                ),
                maxLines = 3,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(16.dp))
            }
        }
        Text(
            text = VideoFormatUtils.formatSize(video.sizeBytes),
            color = VideoMutedText,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun SheetMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(18.dp))
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp)
        )
    }
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = VideoMutedText,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(78.dp)
        )
        Text(
            text = value,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun EmptyVideoPlaceholder(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NoMediaLoopVideo(
                height = 200.dp,
                cornerRadius = 24.dp
            )
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center)
            Text(subtitle, color = VideoMutedText, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/**
 * GALA Video Player Settings screen matching Screenshot 4 ("Arc Player" -> "GALA Video Player"),
 * with Files, Playback, and Display sections and NO Premium banner.
 */
@Composable
private fun VideoPlayerSettingsView(
    settings: VideoPlayerSettings,
    hiddenFolderCount: Int,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onUpdateSettings: (VideoPlayerSettings) -> Unit,
    onOpenHiddenManager: () -> Unit
) {
    var showResumePicker by remember { mutableStateOf(false) }
    var showOrientationPicker by remember { mutableStateOf(false) }
    var showSeekStepPicker by remember { mutableStateOf(false) }
    var showAudioLangPicker by remember { mutableStateOf(false) }
    var showSubLangPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VideoSurfaceDark)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                        append("GALA ")
                    }
                    withStyle(SpanStyle(color = VideoAccentBlue, fontWeight = FontWeight.Bold)) {
                        append("Video Player")
                    }
                },
                fontSize = 21.sp,
                letterSpacing = 0.4.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
        ) {
            SettingsSectionLabel("Files")
            SettingsActionItem(
                icon = Icons.Rounded.VisibilityOff,
                title = "Blacklist",
                subtitle = if (hiddenFolderCount == 0) "Control which folders are visible or hidden." else "$hiddenFolderCount hidden folder(s)",
                onClick = onOpenHiddenManager
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.Description,
                title = "Show .nomedia files",
                subtitle = "Show files in folders containing .nomedia file.",
                checked = settings.showNomediaFiles,
                onCheckedChange = { onUpdateSettings(settings.copy(showNomediaFiles = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.InsertDriveFile,
                title = "Show hidden files",
                subtitle = "Show files starting with dot(.).",
                checked = settings.showHiddenFiles,
                onCheckedChange = { onUpdateSettings(settings.copy(showHiddenFiles = it)) }
            )

            SettingsSectionLabel("Playback")
            SettingsActionItem(
                icon = Icons.Rounded.Restore,
                title = "Resume playback",
                subtitle = settings.resumeMode.label,
                onClick = { showResumePicker = true }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.Brightness6,
                title = "Remember brightness",
                subtitle = "When turned off, the video will follow the system's brightness.",
                checked = settings.rememberBrightness,
                onCheckedChange = { onUpdateSettings(settings.copy(rememberBrightness = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.Headphones,
                title = "Remember background play",
                subtitle = "Remember background play for all videos.",
                checked = settings.rememberBackgroundPlay,
                onCheckedChange = { onUpdateSettings(settings.copy(rememberBackgroundPlay = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.AspectRatio,
                title = "Remember aspect ratio",
                subtitle = "Remember aspect ratio for all videos.",
                checked = settings.rememberAspectRatio,
                onCheckedChange = { onUpdateSettings(settings.copy(rememberAspectRatio = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.Speed,
                title = "Remember speed",
                subtitle = "Remember speed for all videos.",
                checked = settings.rememberSpeed,
                onCheckedChange = { onUpdateSettings(settings.copy(rememberSpeed = it)) }
            )
            SettingsActionItem(
                icon = Icons.Rounded.ScreenRotation,
                title = "Default screen orientation",
                subtitle = settings.defaultOrientation.label,
                onClick = { showOrientationPicker = true }
            )
            SettingsActionItem(
                icon = Icons.Rounded.FastForward,
                title = "Fast forward and rewind time",
                subtitle = "${settings.seekStepSeconds}s",
                onClick = { showSeekStepPicker = true }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.PlayCircleOutline,
                title = "Autoplay next",
                subtitle = "When turned off, exit playback after video ends.",
                checked = settings.autoplayNext,
                onCheckedChange = { onUpdateSettings(settings.copy(autoplayNext = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "Auto PiP",
                subtitle = "Automatically enter Picture-in-Picture mode when switching apps.",
                checked = settings.autoPip,
                onCheckedChange = { onUpdateSettings(settings.copy(autoPip = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.BatteryStd,
                title = "Display clock & battery",
                subtitle = buildList {
                    if (settings.showRemainingTime) add("Remaining Time")
                    if (settings.showClock) add("Clock")
                    if (settings.showBattery) add("Battery Percentage")
                }.joinToString(", ").ifBlank { "Hidden" },
                checked = settings.showClock || settings.showBattery,
                onCheckedChange = { enabled ->
                    onUpdateSettings(
                        settings.copy(showClock = enabled, showBattery = enabled, showRemainingTime = enabled)
                    )
                }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.TouchApp,
                title = "Gesture control",
                subtitle = "Turn on or off gesture controls for brightness, volume, etc.",
                checked = settings.gestureControl,
                onCheckedChange = { onUpdateSettings(settings.copy(gestureControl = it)) }
            )
            SettingsActionItem(
                icon = Icons.Rounded.Language,
                title = "Preferred audio language",
                subtitle = settings.preferredAudioLanguage,
                onClick = { showAudioLangPicker = true }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.ClosedCaption,
                title = "Show subtitles",
                subtitle = "Show subtitles by default",
                checked = settings.showSubtitles,
                onCheckedChange = { onUpdateSettings(settings.copy(showSubtitles = it)) }
            )
            SettingsActionItem(
                icon = Icons.Rounded.Subtitles,
                title = "Preferred subtitle language",
                subtitle = settings.preferredSubtitleLanguage,
                onClick = { showSubLangPicker = true }
            )

            SettingsSectionLabel("Display")
            SettingsSwitchItem(
                icon = Icons.Rounded.History,
                title = "Show Recently Played",
                subtitle = "Turn on to show Recently Played shortcuts.",
                checked = settings.showRecentlyPlayed,
                onCheckedChange = { onUpdateSettings(settings.copy(showRecentlyPlayed = it)) }
            )
            SettingsSwitchItem(
                icon = Icons.Rounded.PlayArrow,
                title = "Show floating play button",
                subtitle = "Quick-resume last played video.",
                checked = settings.showFloatingPlayButton,
                onCheckedChange = { onUpdateSettings(settings.copy(showFloatingPlayButton = it)) }
            )
        }
    }

    if (showResumePicker) {
        OptionPickerDialog(
            title = "Resume playback",
            options = VideoResumeMode.entries.map { it.label },
            selected = settings.resumeMode.label,
            onSelect = { chosen ->
                val mode = VideoResumeMode.entries.first { it.label == chosen }
                onUpdateSettings(settings.copy(resumeMode = mode))
                showResumePicker = false
            },
            onDismiss = { showResumePicker = false }
        )
    }
    if (showOrientationPicker) {
        OptionPickerDialog(
            title = "Default screen orientation",
            options = VideoOrientationMode.entries.map { it.label },
            selected = settings.defaultOrientation.label,
            onSelect = { chosen ->
                val mode = VideoOrientationMode.entries.first { it.label == chosen }
                onUpdateSettings(settings.copy(defaultOrientation = mode))
                showOrientationPicker = false
            },
            onDismiss = { showOrientationPicker = false }
        )
    }
    if (showSeekStepPicker) {
        OptionPickerDialog(
            title = "Fast forward and rewind time",
            options = listOf("5s", "10s", "15s", "30s"),
            selected = "${settings.seekStepSeconds}s",
            onSelect = { chosen ->
                onUpdateSettings(settings.copy(seekStepSeconds = chosen.removeSuffix("s").toIntOrNull() ?: 10))
                showSeekStepPicker = false
            },
            onDismiss = { showSeekStepPicker = false }
        )
    }
    if (showAudioLangPicker) {
        OptionPickerDialog(
            title = "Preferred audio language",
            options = listOf("System default", "English", "हिन्दी", "Japanese", "Spanish", "Korean"),
            selected = settings.preferredAudioLanguage,
            onSelect = { chosen ->
                onUpdateSettings(settings.copy(preferredAudioLanguage = chosen))
                showAudioLangPicker = false
            },
            onDismiss = { showAudioLangPicker = false }
        )
    }
    if (showSubLangPicker) {
        OptionPickerDialog(
            title = "Preferred subtitle language",
            options = listOf("No language preference", "English", "हिन्दी", "Japanese", "Spanish", "Korean"),
            selected = settings.preferredSubtitleLanguage,
            onSelect = { chosen ->
                onUpdateSettings(settings.copy(preferredSubtitleLanguage = chosen))
                showSubLangPicker = false
            },
            onDismiss = { showSubLangPicker = false }
        )
    }
}

@Composable
private fun HiddenFoldersManagerView(
    hiddenFolders: Set<String>,
    allFolders: List<VideoFolder>,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onUnhideFolder: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VideoSurfaceDark)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Blacklist / Hidden Folders", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        if (hiddenFolders.isEmpty()) {
            EmptyVideoPlaceholder(
                icon = Icons.Rounded.Visibility,
                title = "No hidden folders",
                subtitle = "Hide any folder from its 3-dot menu to keep it out of your main list.",
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)
            ) {
                items(hiddenFolders.toList(), key = { it }) { path ->
                    val folderName = allFolders.firstOrNull { it.folderPath == path }?.name
                        ?: path.substringAfterLast('/').ifBlank { path }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = VideoFolderIconGray, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(folderName, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(path, color = VideoMutedText, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { onUnhideFolder(path) }) {
                            Text("Unhide", color = VideoAccentBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        color = VideoMutedText,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
        modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = VideoMutedText, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = VideoMutedText, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = VideoAccentBlue,
                uncheckedThumbColor = Color(0xFFD1D5DB),
                uncheckedTrackColor = Color(0xFF374151)
            )
        )
    }
}

@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VideoSheetBg,
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(option) }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option,
                            color = if (option == selected) VideoAccentBlue else Color.White,
                            fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (option == selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = VideoAccentBlue, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = VideoMutedText) }
        }
    )
}

private tailrec fun Context.findVideoScreenActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findVideoScreenActivity()
    else -> null
}
