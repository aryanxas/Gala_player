package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.GalaApplication
import com.example.browser.BrowserDownloadHelper
import com.example.browser.BrowserSecurityHelper
import com.example.browser.DownloadEnqueueResult
import com.example.browser.DownloadSpeedMetrics
import com.example.browser.HlsDownloader
import com.example.browser.HlsPlaylistParseResult
import com.example.browser.HlsQualityOption
import com.example.browser.HlsSegmentKey
import com.example.browser.LongPressResolution
import com.example.browser.MultiThreadDownloader
import com.example.browser.SniffSource
import com.example.browser.SniffedVideo
import com.example.browser.VideoLongPressHelper
import com.example.browser.VideoSnifferBridge
import com.example.browser.YoutubeDlDownloadManager
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.BrowserShortcutEntity
import com.example.data.preferences.GalaPreferences
import com.example.data.youtube.NewPipeYouTubeClient
import com.example.data.youtube.YouTubeApiResult
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubeTrack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class BrowserModal {
    NONE,
    TABS,
    HISTORY,
    BOOKMARKS,
    DOWNLOADS,
    SETTINGS,
    ADD_SHORTCUT,
    EDIT_SHORTCUT,
    CLEAR_DATA,
    READER,
    SNIFFER
}

enum class DownloadEngineType {
    MULTITHREAD,
    YTDL,
    HLS
}

data class PendingHlsSelection(
    val video: SniffedVideo,
    val variants: List<HlsQualityOption>
)

sealed class LongPressPromptState {
    data object Hidden : LongPressPromptState()
    data class Resolving(val label: String, val postUrl: String? = null) : LongPressPromptState()
    data class Ready(val video: SniffedVideo, val subtitle: String) : LongPressPromptState()
    data class Error(val message: String) : LongPressPromptState()
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String? = null,
    val title: String = "New Tab",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isIncognito: Boolean = false,
    val isDesktopSite: Boolean = false,
    val readerTitle: String = "",
    val readerText: String = "",
    val reloadToken: Int = 0,
    val stopToken: Int = 0,
    val backToken: Int = 0,
    val forwardToken: Int = 0,
    val desktopToken: Int = 0,
    val readerRequestToken: Int = 0,
    val printRequestToken: Int = 0
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val galaApp = application as GalaApplication
    private val browserDao = galaApp.database.browserDao()
    private val prefsRepo = galaApp.preferences
    private val downloadHelper = BrowserDownloadHelper(application, browserDao)
    private val multiThreadDownloader = MultiThreadDownloader(application)
    private val hlsDownloader = HlsDownloader(application)
    private val ytdlManager = YoutubeDlDownloadManager(application)

    private val activeTaskTokens = mutableMapOf<Long, Pair<DownloadEngineType, String>>() // rowId -> (engine, processOrTaskId)

    val preferences: StateFlow<GalaPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GalaPreferences()
    )

    val shortcuts: StateFlow<List<BrowserShortcutEntity>> = browserDao.observeAllShortcuts().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val history: StateFlow<List<BrowserHistoryEntity>> = browserDao.observeHistory().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val downloads: StateFlow<List<BrowserDownloadEntity>> = browserDao.observeDownloads().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val initialTab = BrowserTab()
    private val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: initialTab
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = initialTab
    )

    private val _closedTabIds = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val closedTabIds: SharedFlow<String> = _closedTabIds.asSharedFlow()

    private val _clearWebViewCacheSignal = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val clearWebViewCacheSignal: SharedFlow<Boolean> = _clearWebViewCacheSignal.asSharedFlow()

    private val _isDrawerExpanded = MutableStateFlow(false)
    val isDrawerExpanded: StateFlow<Boolean> = _isDrawerExpanded.asStateFlow()

    private val _isFullScreen = MutableStateFlow(false)
    val isFullScreen: StateFlow<Boolean> = _isFullScreen.asStateFlow()

    private val _isDimmerVisible = MutableStateFlow(false)
    val isDimmerVisible: StateFlow<Boolean> = _isDimmerVisible.asStateFlow()

    private val _isSpeedDialExpanded = MutableStateFlow(true)
    val isSpeedDialExpanded: StateFlow<Boolean> = _isSpeedDialExpanded.asStateFlow()

    private val _activeModal = MutableStateFlow(BrowserModal.NONE)
    val activeModal: StateFlow<BrowserModal> = _activeModal.asStateFlow()

    private val _editingShortcut = MutableStateFlow<BrowserShortcutEntity?>(null)
    val editingShortcut: StateFlow<BrowserShortcutEntity?> = _editingShortcut.asStateFlow()

    private val _statusMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val statusMessage: SharedFlow<String> = _statusMessage.asSharedFlow()

    private val _audioDownloadCompleted = MutableSharedFlow<BrowserDownloadEntity>(extraBufferCapacity = 8)
    val audioDownloadCompleted: SharedFlow<BrowserDownloadEntity> = _audioDownloadCompleted.asSharedFlow()

    private val _sniffedVideosByTab = MutableStateFlow<Map<String, List<SniffedVideo>>>(emptyMap())
    val sniffedVideosByTab: StateFlow<Map<String, List<SniffedVideo>>> = _sniffedVideosByTab.asStateFlow()

    private val _snifferDownloadProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val snifferDownloadProgress: StateFlow<Map<String, Int>> = _snifferDownloadProgress.asStateFlow()

    private val _activeDownloadMetrics = MutableStateFlow<Map<Long, DownloadSpeedMetrics>>(emptyMap())
    val activeDownloadMetrics: StateFlow<Map<Long, DownloadSpeedMetrics>> = _activeDownloadMetrics.asStateFlow()

    private val _isExtractingPage = MutableStateFlow(false)
    val isExtractingPage: StateFlow<Boolean> = _isExtractingPage.asStateFlow()

    private val _extractionError = MutableStateFlow<String?>(null)
    val extractionError: StateFlow<String?> = _extractionError.asStateFlow()

    private val _pendingHlsSelection = MutableStateFlow<PendingHlsSelection?>(null)
    val pendingHlsSelection: StateFlow<PendingHlsSelection?> = _pendingHlsSelection.asStateFlow()

    private val _isParsingHls = MutableStateFlow<String?>(null)
    val isParsingHls: StateFlow<String?> = _isParsingHls.asStateFlow()

    private val _downloadedSnifferIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedSnifferIds: StateFlow<Set<String>> = _downloadedSnifferIds.asStateFlow()

    private val _probingSizeIds = MutableStateFlow<Set<String>>(emptySet())
    val probingSizeIds: StateFlow<Set<String>> = _probingSizeIds.asStateFlow()

    private val _resolvingPlayVideoId = MutableStateFlow<String?>(null)
    val resolvingPlayVideoId: StateFlow<String?> = _resolvingPlayVideoId.asStateFlow()

    private val _playingOnlineVideo = MutableStateFlow<SniffedVideo?>(null)
    val playingOnlineVideo: StateFlow<SniffedVideo?> = _playingOnlineVideo.asStateFlow()

    private val _longPressPrompt = MutableStateFlow<LongPressPromptState>(LongPressPromptState.Hidden)
    val longPressPrompt: StateFlow<LongPressPromptState> = _longPressPrompt.asStateFlow()

    private var longPressRequestSeq = 0L
    private var lastLongPressShownMs = 0L

    private val _lastRecordedByTab = mutableMapOf<String, String>()
    private val inspectedNewPipeKeys = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            // Sync any previously active downloads on startup
            handleNewlyCompleted(downloadHelper.syncActiveDownloads())
        }
    }

    // --- UI chrome controls ---
    fun toggleDrawer() {
        _isDrawerExpanded.update { !it }
    }

    fun setDrawerExpanded(expanded: Boolean) {
        _isDrawerExpanded.value = expanded
    }

    fun toggleFullScreen() {
        val next = !_isFullScreen.value
        _isFullScreen.value = next
        if (next) _isDrawerExpanded.value = false
    }

    fun exitFullScreen() {
        _isFullScreen.value = false
    }

    fun toggleDimmer() {
        _isDimmerVisible.update { !it }
        if (_isDimmerVisible.value) _isDrawerExpanded.value = false
    }

    fun hideDimmer() {
        _isDimmerVisible.value = false
    }

    fun toggleSpeedDialExpanded() {
        _isSpeedDialExpanded.update { !it }
    }

    fun openModal(modal: BrowserModal) {
        dismissLongPressPrompt()
        _isDrawerExpanded.value = false
        _activeModal.value = modal
    }

    fun closeModal() {
        _activeModal.value = BrowserModal.NONE
        _editingShortcut.value = null
    }

    fun startEditShortcut(shortcut: BrowserShortcutEntity) {
        _editingShortcut.value = shortcut
        _activeModal.value = BrowserModal.EDIT_SHORTCUT
    }

    // --- Tabs ---
    fun newTab(url: String? = null, incognito: Boolean = false) {
        val safeUrl = url?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
        val tab = BrowserTab(
            url = safeUrl,
            title = if (incognito) "Incognito" else "New Tab",
            isIncognito = incognito,
            isDesktopSite = preferences.value.browserDesktopSiteDefault
        )
        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        _isDrawerExpanded.value = false
        _activeModal.value = BrowserModal.NONE
        if (incognito) {
            emitStatus("Incognito tab opened")
        }
    }

    fun openNewIncognitoTab() = newTab(url = null, incognito = true)

    fun switchTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            dismissLongPressPrompt()
            _activeTabId.value = tabId
            _activeModal.value = BrowserModal.NONE
            _isDrawerExpanded.value = false
        }
    }

    fun closeTab(tabId: String) {
        val current = _tabs.value
        val index = current.indexOfFirst { it.id == tabId }
        if (index == -1) return

        if (_activeTabId.value == tabId) {
            dismissLongPressPrompt()
        }
        _lastRecordedByTab.remove(tabId)
        _sniffedVideosByTab.update { it - tabId }
        _closedTabIds.tryEmit(tabId)

        if (current.size == 1) {
            val fresh = BrowserTab(isDesktopSite = preferences.value.browserDesktopSiteDefault)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
            _isFullScreen.value = false
            _isDrawerExpanded.value = false
            return
        }

        val remaining = current.toMutableList().apply { removeAt(index) }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            val nextIdx = (index - 1).coerceAtLeast(0)
            _activeTabId.value = remaining[nextIdx].id
        }
    }

    fun closeActiveTab() = closeTab(_activeTabId.value)

    fun closeAllTabs(incognitoOnly: Boolean = false) {
        val current = _tabs.value
        val toClose = current.filter { !incognitoOnly || it.isIncognito }
        toClose.forEach {
            _lastRecordedByTab.remove(it.id)
            _sniffedVideosByTab.update { map -> map - it.id }
            _closedTabIds.tryEmit(it.id)
        }
        val remaining = current.filter { incognitoOnly && !it.isIncognito }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab(isDesktopSite = preferences.value.browserDesktopSiteDefault)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (remaining.none { it.id == _activeTabId.value }) {
                _activeTabId.value = remaining.last().id
            }
        }
    }

    // --- Navigation ---
    fun navigate(rawInput: String) {
        val template = preferences.value.browserSearchEngine
        val safeUrl = BrowserSecurityHelper.normalizeUserInput(rawInput, template)
        if (safeUrl == null) {
            emitStatus("Blocked unsafe link or address")
            return
        }
        dismissLongPressPrompt()
        _sniffedVideosByTab.update { it - _activeTabId.value }
        _extractionError.value = null
        updateTab(_activeTabId.value) { tab ->
            tab.copy(
                url = safeUrl,
                title = BrowserSecurityHelper.extractDomain(safeUrl).ifBlank { "Loading…" },
                isLoading = true,
                progress = 10,
                readerTitle = "",
                readerText = ""
            )
        }
        _isDrawerExpanded.value = false
        _activeModal.value = BrowserModal.NONE
    }

    fun goHome() {
        dismissLongPressPrompt()
        _sniffedVideosByTab.update { it - _activeTabId.value }
        _extractionError.value = null
        updateTab(_activeTabId.value) { tab ->
            tab.copy(
                url = null,
                title = if (tab.isIncognito) "Incognito" else "New Tab",
                isLoading = false,
                progress = 0,
                canGoBack = false,
                canGoForward = false,
                readerTitle = "",
                readerText = ""
            )
        }
        _isDrawerExpanded.value = false
    }

    fun triggerReload() {
        updateTab(_activeTabId.value) { tab ->
            if (tab.url == null) tab else tab.copy(reloadToken = tab.reloadToken + 1, isLoading = true)
        }
    }

    fun triggerStop() {
        updateTab(_activeTabId.value) { tab ->
            tab.copy(stopToken = tab.stopToken + 1, isLoading = false, progress = 0)
        }
    }

    fun triggerBack() {
        updateTab(_activeTabId.value) { it.copy(backToken = it.backToken + 1) }
    }

    fun triggerForward() {
        updateTab(_activeTabId.value) { it.copy(forwardToken = it.forwardToken + 1) }
    }

    fun toggleDesktopSiteForActiveTab() {
        updateTab(_activeTabId.value) { tab ->
            val next = !tab.isDesktopSite
            emitStatus(if (next) "Desktop site enabled" else "Mobile site enabled")
            tab.copy(isDesktopSite = next, desktopToken = tab.desktopToken + 1)
        }
        _isDrawerExpanded.value = false
    }

    fun requestReaderMode() {
        val current = activeTab.value
        if (current.url == null) {
            emitStatus("Open a webpage first to use Reader Mode")
            return
        }
        _isDrawerExpanded.value = false
        updateTab(current.id) { it.copy(readerRequestToken = it.readerRequestToken + 1) }
    }

    fun setReaderContent(tabId: String, title: String, text: String) {
        val clean = text.trim()
        if (clean.length < 40) {
            emitStatus("No readable article text found on this page")
            return
        }
        updateTab(tabId) { it.copy(readerTitle = title.ifBlank { it.title }, readerText = clean) }
        _activeModal.value = BrowserModal.READER
    }

    fun requestPrint() {
        val current = activeTab.value
        if (current.url == null) {
            emitStatus("Open a webpage first to print")
            return
        }
        _isDrawerExpanded.value = false
        updateTab(current.id) { it.copy(printRequestToken = it.printRequestToken + 1) }
    }

    fun onPageStarted(tabId: String, url: String) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) return
        updateTab(tabId) { tab ->
            tab.copy(
                url = url,
                isLoading = true,
                progress = 15
            )
        }
    }

    fun onProgressChanged(tabId: String, progress: Int) {
        updateTab(tabId) { tab ->
            tab.copy(
                progress = progress.coerceIn(0, 100),
                isLoading = progress in 1..99
            )
        }
    }

    fun onPageFinished(
        tabId: String,
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) return
        val tabSnapshot = _tabs.value.firstOrNull { it.id == tabId }
        val resolvedTitle = title.trim().ifBlank { BrowserSecurityHelper.extractDomain(url) }
        updateTab(tabId) { tab ->
            tab.copy(
                url = url,
                title = resolvedTitle,
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
        if (tabSnapshot != null && !tabSnapshot.isIncognito) {
            recordHistory(tabId, resolvedTitle, url)
        }
    }

    fun onNavStateUpdated(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        updateTab(tabId) { tab ->
            if (tab.canGoBack == canGoBack && tab.canGoForward == canGoForward) tab
            else tab.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }

    fun onTitleReceived(tabId: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        updateTab(tabId) { tab -> tab.copy(title = clean) }
    }

    private fun recordHistory(tabId: String, title: String, url: String) {
        val prev = _lastRecordedByTab[tabId]
        if (prev == url) return
        _lastRecordedByTab[tabId] = url
        viewModelScope.launch {
            browserDao.insertHistory(
                BrowserHistoryEntity(
                    title = title.take(160),
                    url = url,
                    visitedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    // --- Bookmarks & Speed Dial ---
    fun toggleBookmarkForActiveTab() {
        val tab = activeTab.value
        val currentUrl = tab.url
        if (currentUrl == null) {
            openModal(BrowserModal.ADD_SHORTCUT)
            return
        }
        viewModelScope.launch {
            val existing = browserDao.findShortcutByUrl(currentUrl)
            if (existing != null) {
                browserDao.deleteShortcutById(existing.id)
                emitStatus("Removed from bookmarks")
            } else {
                val count = browserDao.getAllShortcutsOnce().size
                val color = BrowserSecurityHelper.ACCENT_PALETTE[count % BrowserSecurityHelper.ACCENT_PALETTE.size]
                val domain = BrowserSecurityHelper.extractDomain(currentUrl)
                val label = tab.title.ifBlank { domain }.take(18)
                browserDao.upsertShortcut(
                    BrowserShortcutEntity(
                        id = "sc_${UUID.randomUUID()}",
                        title = label,
                        url = currentUrl,
                        accentHex = color,
                        sortOrder = count,
                        isSpeedDial = true
                    )
                )
                emitStatus("Saved to Speed Dial")
            }
        }
    }

    fun saveShortcut(existingId: String?, title: String, rawUrl: String, accentHex: Long) {
        val trimmedUrl = rawUrl.trim()
        val candidate = if (trimmedUrl.startsWith("http://", true) || trimmedUrl.startsWith("https://", true)) {
            trimmedUrl
        } else {
            "https://$trimmedUrl"
        }
        if (!BrowserSecurityHelper.isSafeHttpUrl(candidate)) {
            emitStatus("Enter a valid http or https website address")
            return
        }
        val cleanTitle = title.trim().ifBlank { BrowserSecurityHelper.extractDomain(candidate) }.take(20)
        viewModelScope.launch {
            val count = browserDao.getAllShortcutsOnce().size
            val entity = BrowserShortcutEntity(
                id = existingId ?: "sc_${UUID.randomUUID()}",
                title = cleanTitle,
                url = candidate,
                accentHex = accentHex,
                sortOrder = if (existingId != null) {
                    browserDao.getAllShortcutsOnce().firstOrNull { it.id == existingId }?.sortOrder ?: count
                } else count,
                isSpeedDial = true
            )
            browserDao.upsertShortcut(entity)
            closeModal()
            emitStatus(if (existingId != null) "Shortcut updated" else "Added to Speed Dial")
        }
    }

    fun deleteShortcut(id: String) {
        viewModelScope.launch {
            browserDao.deleteShortcutById(id)
            closeModal()
            emitStatus("Shortcut removed")
        }
    }

    // --- History ---
    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            browserDao.deleteHistoryItem(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            browserDao.clearAllHistory()
            _lastRecordedByTab.clear()
            emitStatus("Browsing history cleared")
        }
    }

    // --- Downloads (1DM-style Multi-Threaded + DownloadManager fallback) ---
    fun enqueueDownload(
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        suggestedName: String? = null
    ) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) {
            emitStatus("Only secure http/https links can be downloaded.")
            return
        }
        val threads = preferences.value.browserDownloadThreads
        val safeName = BrowserSecurityHelper.sanitizeFileName(
            rawName = suggestedName,
            url = url,
            contentDisposition = contentDisposition,
            mimeType = mimeType
        )
        val headers = buildMap {
            userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
            activeTab.value.url?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }?.let { put("Referer", it) }
        }
        val taskId = "mt_${System.currentTimeMillis()}"
        viewModelScope.launch {
            val rowId = browserDao.insertDownload(
                BrowserDownloadEntity(
                    downloadManagerId = -1L,
                    fileName = safeName,
                    url = url,
                    mimeType = mimeType?.substringBefore(';')?.trim().orEmpty(),
                    subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER,
                    status = "RUNNING",
                    bytesDownloaded = 0L,
                    totalBytes = -1L,
                    localUri = "",
                    createdAtMs = System.currentTimeMillis()
                )
            )
            activeTaskTokens[rowId] = DownloadEngineType.MULTITHREAD to taskId
            emitStatus("High-speed download started ($threads threads)")

            val result = multiThreadDownloader.download(
                taskId = taskId,
                url = url,
                fileName = safeName,
                mimeType = mimeType?.substringBefore(';')?.trim().orEmpty(),
                headers = headers,
                threadCount = threads
            ) { metrics ->
                _activeDownloadMetrics.update { it + (rowId to metrics) }
            }

            activeTaskTokens.remove(rowId)
            _activeDownloadMetrics.update { it - rowId }

            result.onSuccess { info ->
                browserDao.updateDownloadStatus(rowId, "COMPLETED", info.sizeBytes, info.sizeBytes, info.localUri)
                val entity = BrowserDownloadEntity(
                    id = rowId,
                    downloadManagerId = -1L,
                    fileName = info.fileName,
                    url = url,
                    mimeType = info.mimeType,
                    subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER,
                    status = "COMPLETED",
                    bytesDownloaded = info.sizeBytes,
                    totalBytes = info.sizeBytes,
                    localUri = info.localUri
                )
                handleNewlyCompleted(listOf(entity))
            }.onFailure { err ->
                browserDao.updateDownloadStatus(rowId, "FAILED", 0L, -1L, "")
                val msg = err.localizedMessage?.take(90) ?: "Download failed"
                emitStatus(msg)
            }
        }
    }

    fun cancelActiveDownload(rowId: Long) {
        val token = activeTaskTokens.remove(rowId) ?: return
        val (engine, id) = token
        when (engine) {
            DownloadEngineType.HLS -> hlsDownloader.cancel(id)
            DownloadEngineType.YTDL -> ytdlManager.cancelDownload(id)
            DownloadEngineType.MULTITHREAD -> multiThreadDownloader.cancel(id)
        }
        _activeDownloadMetrics.update { it - rowId }
        viewModelScope.launch {
            browserDao.updateDownloadStatus(rowId, "FAILED", 0L, -1L, "")
            emitStatus("Download cancelled")
        }
    }

    fun setDownloadThreads(threads: Int) {
        viewModelScope.launch {
            prefsRepo.setBrowserDownloadThreads(threads)
            emitStatus("Download threads set to $threads")
        }
    }

    fun syncDownloads() {
        viewModelScope.launch {
            handleNewlyCompleted(downloadHelper.syncActiveDownloads())
        }
    }

    fun handleSystemDownloadComplete(downloadManagerId: Long) {
        viewModelScope.launch {
            val completed = downloadHelper.handleSystemDownloadComplete(downloadManagerId)
            if (completed != null) {
                handleNewlyCompleted(listOf(completed))
            }
        }
    }

    private fun handleNewlyCompleted(items: List<BrowserDownloadEntity>) {
        items.forEach { item ->
            if (BrowserSecurityHelper.isAudioDownload(item.fileName, item.mimeType)) {
                _audioDownloadCompleted.tryEmit(item)
                emitStatus("Saved ${item.fileName} to Downloads/Gala Player")
            } else {
                emitStatus("Downloaded ${item.fileName}")
            }
        }
    }

    fun deleteDownloadRecord(id: Long) {
        viewModelScope.launch { browserDao.deleteDownloadRecord(id) }
    }

    fun clearDownloadRecords() {
        viewModelScope.launch {
            browserDao.clearAllDownloadRecords()
            emitStatus("Download list cleared")
        }
    }

    // --- Preferences & Privacy ---
    fun toggleDarkMode() {
        viewModelScope.launch {
            val next = !preferences.value.browserDarkModeEnabled
            prefsRepo.setBrowserDarkModeEnabled(next)
            emitStatus(if (next) "Web dark mode on" else "Web dark mode off")
        }
    }

    fun toggleKeepAwake() {
        viewModelScope.launch {
            val next = !preferences.value.browserKeepAwake
            prefsRepo.setBrowserKeepAwake(next)
            emitStatus(if (next) "Screen will stay awake" else "Default screen timeout")
        }
    }

    fun toggleRotationLocked() {
        viewModelScope.launch {
            val next = !preferences.value.browserRotationLocked
            prefsRepo.setBrowserRotationLocked(next)
            emitStatus(if (next) "Portrait rotation locked" else "Auto-rotate enabled")
        }
    }

    fun setBrightness(level: Float) {
        viewModelScope.launch {
            prefsRepo.setBrowserBrightness(level)
        }
    }

    fun setSearchEngine(template: String) {
        viewModelScope.launch {
            prefsRepo.setBrowserSearchEngine(template)
        }
    }

    fun setDesktopSiteDefault(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBrowserDesktopSiteDefault(enabled)
        }
    }

    fun clearSelectedData(
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearDownloadHistory: Boolean
    ) {
        viewModelScope.launch {
            if (clearHistory) {
                browserDao.clearAllHistory()
                _lastRecordedByTab.clear()
            }
            if (clearCookies) {
                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.removeAllCookies(null)
                    cm.flush()
                }
            }
            if (clearCache) {
                _clearWebViewCacheSignal.tryEmit(true)
            }
            if (clearDownloadHistory) {
                browserDao.clearAllDownloadRecords()
            }
            closeModal()
            emitStatus("Selected browser data cleared")
        }
    }

    // --- Video Sniffer & NewPipeExtractor / youtubedl-android ---
    fun onYouTubePageDetected(
        tabId: String,
        rawUrl: String,
        rawTitle: String?,
        userAgent: String?
    ) {
        val videoId = VideoSnifferBridge.extractYouTubeVideoId(rawUrl) ?: return
        val detected = VideoSnifferBridge.buildDetectedYouTubeVideo(rawUrl, rawTitle, userAgent) ?: return

        // Keep address bar & title synced during m.youtube.com SPA navigations
        updateTab(tabId) { tab ->
            val updatedUrl = if (tab.url != detected.url) detected.url else tab.url
            val betterTitle = detected.title.takeIf {
                it.isNotBlank() && !it.startsWith("YouTube Video (") && !it.startsWith("YouTube Short (")
            }
            tab.copy(
                url = updatedUrl,
                title = betterTitle ?: tab.title
            )
        }

        // Upsert Detected Media (1) entry immediately with stable id YT_PAGE_<videoId>
        _sniffedVideosByTab.update { map ->
            val current = map[tabId].orEmpty()
            val existingIdx = current.indexOfFirst { it.id == detected.id }
            if (existingIdx >= 0) {
                val existing = current[existingIdx]
                val incomingIsRealTitle = !detected.title.startsWith("YouTube Video (") &&
                    !detected.title.startsWith("YouTube Short (")
                val existingIsFallback = existing.title.startsWith("YouTube Video (") ||
                    existing.title.startsWith("YouTube Short (")
                val nextTitle = if (incomingIsRealTitle && (existingIsFallback || existing.title != detected.title)) {
                    detected.title
                } else {
                    existing.title
                }
                val updated = existing.copy(title = nextTitle, url = detected.url)
                val list = current.toMutableList().apply { set(existingIdx, updated) }
                map + (tabId to list)
            } else {
                val updated = (listOf(detected) + current).take(50)
                map + (tabId to updated)
            }
        }

        // Automatically enrich the entry with NewPipeExtractor direct stream info (once per tab/videoId)
        val inspectKey = "$tabId:$videoId"
        if (inspectedNewPipeKeys.add(inspectKey)) {
            viewModelScope.launch {
                val track = YouTubeTrack(
                    videoId = videoId,
                    title = detected.title,
                    channelTitle = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
                when (val res = YouTubeMusicRepository.extractPlayableStreams(track, forceRefresh = false)) {
                    is YouTubeApiResult.Success -> {
                        val bestMuxed = res.data.videoCandidates.firstOrNull {
                            it is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo
                        } as? NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo
                        val bestAudio = res.data.audioCandidates.firstOrNull {
                            it is NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly
                        } as? NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly
                        val resolvedStreamUrl = bestMuxed?.url ?: bestAudio?.url
                        val qualityHint = bestMuxed?.label ?: bestAudio?.label
                        if (resolvedStreamUrl != null) {
                            _sniffedVideosByTab.update { map ->
                                val list = map[tabId] ?: return@update map
                                map + (
                                    tabId to list.map { item ->
                                        if (item.id == detected.id) {
                                            item.copy(
                                                streamUrl = resolvedStreamUrl,
                                                resolution = qualityHint ?: item.resolution,
                                                isAudioOnly = bestMuxed == null && bestAudio != null
                                            )
                                        } else item
                                    }
                                    )
                            }
                        }
                    }
                    is YouTubeApiResult.Error -> Unit
                }
            }
        }
    }

    fun onVideoSniffed(tabId: String, video: SniffedVideo) {
        var added = false
        _sniffedVideosByTab.update { map ->
            val current = map[tabId].orEmpty()
            val alreadyExists = current.any {
                (video.id.startsWith("YT_PAGE_") && it.id == video.id) ||
                    (it.url == video.url && it.formatId == video.formatId)
            }
            if (alreadyExists) map
            else {
                added = true
                val updated = (listOf(video) + current).take(50)
                map + (tabId to updated)
            }
        }
        if (added && video.fileSizeBytes <= 0L && !video.extension.equals("m3u8", ignoreCase = true) && video.source != SniffSource.EXTRACTED) {
            probeSniffedVideoSize(tabId, video)
        }
    }

    private fun probeSniffedVideoSize(tabId: String, video: SniffedVideo) {
        if (_probingSizeIds.value.contains(video.id)) return
        _probingSizeIds.update { it + video.id }
        viewModelScope.launch {
            val len = runCatching {
                multiThreadDownloader.probeContentLength(video.url, buildSnifferHeaders(video))
            }.getOrDefault(-1L)
            _probingSizeIds.update { it - video.id }
            if (len > 0L) {
                _sniffedVideosByTab.update { map ->
                    val list = map[tabId] ?: return@update map
                    map + (tabId to list.map { if (it.id == video.id) it.copy(fileSizeBytes = len) else it })
                }
            }
        }
    }

    fun playSniffedVideoOnline(video: SniffedVideo) {
        if (_resolvingPlayVideoId.value != null) return
        val directUrl = video.streamUrl?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
        if (directUrl != null || (video.source != SniffSource.EXTRACTED && BrowserSecurityHelper.isSafeHttpUrl(video.url))) {
            _playingOnlineVideo.value = if (directUrl != null) video else video.copy(streamUrl = video.url)
            return
        }
        _resolvingPlayVideoId.value = video.id
        viewModelScope.launch {
            // Try fast NewPipeExtractor resolution first for YouTube video/Shorts entries
            val ytId = VideoSnifferBridge.extractYouTubeVideoId(video.url)
            if (ytId != null) {
                val track = YouTubeTrack(
                    videoId = ytId,
                    title = video.title,
                    channelTitle = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
                )
                val npRes = YouTubeMusicRepository.extractPlayableStreams(track, forceRefresh = false)
                if (npRes is YouTubeApiResult.Success) {
                    val best = npRes.data.videoCandidates.firstOrNull {
                        it is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo
                    } as? NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo
                    val fallbackAudio = npRes.data.audioCandidates.firstOrNull {
                        it is NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly
                    } as? NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly
                    val streamUrl = best?.url ?: fallbackAudio?.url
                    if (!streamUrl.isNullOrBlank()) {
                        _resolvingPlayVideoId.value = null
                        val updated = video.copy(
                            streamUrl = streamUrl,
                            isAudioOnly = best == null && fallbackAudio != null
                        )
                        _sniffedVideosByTab.update { map ->
                            map.mapValues { (_, list) ->
                                list.map { if (it.id == video.id) updated else it }
                            }
                        }
                        _playingOnlineVideo.value = updated
                        return@launch
                    }
                }
            }

            val res = ytdlManager.resolvePlayableStreamUrl(video)
            _resolvingPlayVideoId.value = null
            res.onSuccess { resolvedUrl ->
                _sniffedVideosByTab.update { map ->
                    map.mapValues { (_, list) ->
                        list.map { if (it.id == video.id) it.copy(streamUrl = resolvedUrl) else it }
                    }
                }
                _playingOnlineVideo.value = video.copy(streamUrl = resolvedUrl)
            }.onFailure { err ->
                emitStatus(err.localizedMessage?.take(100) ?: "Could not start online playback")
            }
        }
    }

    fun dismissOnlinePlayer() {
        _playingOnlineVideo.value = null
    }

    fun clearSniffedVideosForActiveTab() {
        _sniffedVideosByTab.update { it - _activeTabId.value }
        _extractionError.value = null
    }

    fun dismissLongPressPrompt() {
        longPressRequestSeq++
        if (_longPressPrompt.value !is LongPressPromptState.Hidden) {
            _longPressPrompt.value = LongPressPromptState.Hidden
        }
    }

    fun onWebViewScrolled() {
        val current = _longPressPrompt.value
        if (current is LongPressPromptState.Hidden) return
        if (current is LongPressPromptState.Resolving) return
        // Avoid accidental dismissal from layout-adjustment scroll events right after long-press
        if (System.currentTimeMillis() - lastLongPressShownMs < 450L) return
        dismissLongPressPrompt()
    }

    fun openDetectedMediaFromPrompt() {
        dismissLongPressPrompt()
        openModal(BrowserModal.SNIFFER)
    }

    fun downloadLongPressedVideo() {
        val ready = _longPressPrompt.value as? LongPressPromptState.Ready ?: return
        dismissLongPressPrompt()
        downloadSniffedVideo(ready.video)
    }

    fun onVideoLongPressed(tabId: String, payloadJson: String, userAgent: String?) {
        val payload = VideoLongPressHelper.parsePayload(payloadJson) ?: return
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: activeTab.value
        val candidates = _sniffedVideosByTab.value[tabId].orEmpty()

        val seq = ++longPressRequestSeq
        lastLongPressShownMs = System.currentTimeMillis()

        when (
            val resolution = VideoLongPressHelper.resolveLongPressedVideo(
                payload = payload,
                candidates = candidates,
                fallbackPageUrl = tab.url,
                fallbackPageTitle = tab.title,
                userAgent = userAgent
            )
        ) {
            is LongPressResolution.Resolved -> {
                onVideoSniffed(tabId, resolution.video)
                _longPressPrompt.value = LongPressPromptState.Ready(
                    video = resolution.video,
                    subtitle = VideoLongPressHelper.buildPromptSubtitle(resolution.video)
                )
            }

            is LongPressResolution.Protected -> {
                _longPressPrompt.value = LongPressPromptState.Error(resolution.message)
            }

            is LongPressResolution.Unresolved -> {
                _longPressPrompt.value = LongPressPromptState.Error(resolution.message)
            }

            is LongPressResolution.NeedsExtraction -> {
                val postUrl = resolution.postUrl
                _longPressPrompt.value = LongPressPromptState.Resolving(
                    label = "Finding stream for this video…",
                    postUrl = postUrl
                )
                viewModelScope.launch {
                    val headers = VideoSnifferBridge.buildPageHeaders(postUrl, userAgent)
                    val result = ytdlManager.extractPageFormats(postUrl, headers)
                    if (seq != longPressRequestSeq) return@launch
                    result.onSuccess { extracted ->
                        _sniffedVideosByTab.update { map ->
                            val existing = map[tabId].orEmpty()
                            val merged = (extracted + existing)
                                .distinctBy { "${it.url}_${it.formatId.orEmpty()}" }
                                .take(50)
                            map + (tabId to merged)
                        }
                        val best = VideoLongPressHelper.pickBestFormat(extracted)
                        if (best != null) {
                            lastLongPressShownMs = System.currentTimeMillis()
                            val enriched = best.copy(
                                referer = best.referer ?: headers["Referer"],
                                origin = best.origin ?: headers["Origin"],
                                userAgent = best.userAgent ?: headers["User-Agent"],
                                cookie = best.cookie ?: headers["Cookie"]
                            )
                            _longPressPrompt.value = LongPressPromptState.Ready(
                                video = enriched,
                                subtitle = VideoLongPressHelper.buildPromptSubtitle(enriched)
                            )
                        } else {
                            Log.w(
                                VideoLongPressHelper.TAG,
                                "Auto-extract succeeded for $postUrl but returned 0 playable formats"
                            )
                            _longPressPrompt.value = LongPressPromptState.Error(
                                "Could not resolve direct stream for this video — try Extract Page"
                            )
                        }
                    }.onFailure { err ->
                        Log.w(
                            VideoLongPressHelper.TAG,
                            "Auto-extract failed for $postUrl (srcType=${payload.srcType}, " +
                                "candidates=${candidates.size}): ${err.localizedMessage}"
                        )
                        lastLongPressShownMs = System.currentTimeMillis()
                        _longPressPrompt.value = LongPressPromptState.Error(
                            "Could not resolve direct stream for this video — try Extract Page"
                        )
                    }
                }
            }
        }
    }

    fun extractActivePageWithYoutubeDl(userAgent: String?) {
        val tab = activeTab.value
        val pageUrl = tab.url
        if (pageUrl == null || !BrowserSecurityHelper.isSafeHttpUrl(pageUrl)) {
            emitStatus("Open a webpage first to extract media")
            return
        }
        if (_isExtractingPage.value) return
        _isExtractingPage.value = true
        _extractionError.value = null

        viewModelScope.launch {
            val headers = VideoSnifferBridge.buildPageHeaders(pageUrl, userAgent)
            val result = ytdlManager.extractPageFormats(pageUrl, headers)
            _isExtractingPage.value = false
            result.onSuccess { extracted ->
                _sniffedVideosByTab.update { map ->
                    val existing = map[tab.id].orEmpty()
                    val merged = (extracted + existing)
                        .distinctBy { "${it.url}_${it.formatId.orEmpty()}" }
                        .take(50)
                    map + (tab.id to merged)
                }
                emitStatus("Found ${extracted.size} format${if (extracted.size == 1) "" else "s"}")
            }.onFailure { err ->
                val msg = err.localizedMessage?.take(120)?.takeIf { it.isNotBlank() }
                    ?: "Could not extract media from this page"
                _extractionError.value = msg
                emitStatus(msg)
            }
        }
    }

    private fun buildSnifferHeaders(video: SniffedVideo): Map<String, String> = buildMap {
        video.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
        video.origin?.takeIf { it.isNotBlank() }?.let { put("Origin", it) }
        video.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
        video.cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
    }

    fun dismissHlsQualitySelection() {
        _pendingHlsSelection.value = null
    }

    fun confirmHlsQualitySelection(option: HlsQualityOption) {
        val pending = _pendingHlsSelection.value ?: return
        _pendingHlsSelection.value = null
        val video = pending.video
        if (_snifferDownloadProgress.value.containsKey(video.id)) return

        val headers = buildSnifferHeaders(video)
        _isParsingHls.value = video.id
        viewModelScope.launch {
            val parseResult = hlsDownloader.fetchAndParsePlaylist(option.url, headers)
            _isParsingHls.value = null
            when (parseResult) {
                is HlsPlaylistParseResult.Media -> {
                    startHlsSegmentDownload(
                        video = video,
                        segments = parseResult.segments,
                        segmentKey = parseResult.key,
                        headers = headers,
                        qualityLabel = option.label
                    )
                }
                is HlsPlaylistParseResult.Master -> {
                    _pendingHlsSelection.value = PendingHlsSelection(video, parseResult.variants)
                }
                is HlsPlaylistParseResult.Error -> {
                    emitStatus(parseResult.message)
                }
            }
        }
    }

    private fun startHlsSegmentDownload(
        video: SniffedVideo,
        segments: List<String>,
        segmentKey: HlsSegmentKey?,
        headers: Map<String, String>,
        qualityLabel: String?
    ) {
        val taskId = "hls_${video.id.replace(Regex("[^A-Za-z0-9_]"), "_")}_${System.currentTimeMillis()}"
        _snifferDownloadProgress.update { it + (video.id to 0) }
        val baseTitle = video.title.substringBeforeLast('.').ifBlank { "gala_video" }
        val labeledTitle = if (!qualityLabel.isNullOrBlank()) "${baseTitle}_$qualityLabel" else baseTitle
        val targetFileName = BrowserSecurityHelper.sanitizeFileName(
            rawName = "$labeledTitle.mp4",
            url = video.url,
            mimeType = "video/mp4"
        )

        viewModelScope.launch {
            val rowId = browserDao.insertDownload(
                BrowserDownloadEntity(
                    downloadManagerId = -1L,
                    fileName = targetFileName,
                    url = video.url,
                    mimeType = "video/mp4",
                    subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER,
                    status = "RUNNING",
                    bytesDownloaded = 0L,
                    totalBytes = -1L,
                    localUri = "",
                    createdAtMs = System.currentTimeMillis()
                )
            )
            activeTaskTokens[rowId] = DownloadEngineType.HLS to taskId
            emitStatus("Downloading ${segments.size} HLS segments for $targetFileName")

            val result = hlsDownloader.downloadAndMergeToMp4(
                taskId = taskId,
                title = labeledTitle,
                segments = segments,
                segmentKey = segmentKey,
                headers = headers
            ) { percent, _ ->
                _snifferDownloadProgress.update { it + (video.id to percent) }
                _activeDownloadMetrics.update {
                    it + (rowId to DownloadSpeedMetrics(percent = percent, activeThreads = 1))
                }
            }

            activeTaskTokens.remove(rowId)
            _activeDownloadMetrics.update { it - rowId }
            _snifferDownloadProgress.update { it - video.id }

            result.onSuccess { info ->
                _downloadedSnifferIds.update { it + video.id }
                browserDao.updateDownloadStatus(
                    id = rowId,
                    status = "COMPLETED",
                    bytes = info.sizeBytes,
                    total = info.sizeBytes,
                    localUri = info.localUri
                )
                emitStatus("Saved ${info.fileName} to Downloads/Gala Player")
            }.onFailure { err ->
                browserDao.updateDownloadStatus(
                    id = rowId,
                    status = "FAILED",
                    bytes = 0L,
                    total = -1L,
                    localUri = ""
                )
                emitStatus(
                    err.localizedMessage?.take(100)?.takeIf { it.isNotBlank() } ?: "HLS download failed"
                )
            }
        }
    }

    fun downloadSniffedVideo(video: SniffedVideo) {
        if (_snifferDownloadProgress.value.containsKey(video.id)) return
        if (_isParsingHls.value != null && _isParsingHls.value == video.id) return

        // HLS .m3u8 streams: fetch & parse manifest with OkHttp + captured headers
        if (video.extension.equals("m3u8", ignoreCase = true) && video.source != SniffSource.EXTRACTED) {
            val headers = buildSnifferHeaders(video)
            _isParsingHls.value = video.id
            emitStatus("Reading HLS playlist…")
            viewModelScope.launch {
                val parseResult = hlsDownloader.fetchAndParsePlaylist(video.url, headers)
                _isParsingHls.value = null
                when (parseResult) {
                    is HlsPlaylistParseResult.Master -> {
                        _pendingHlsSelection.value = PendingHlsSelection(video, parseResult.variants)
                    }
                    is HlsPlaylistParseResult.Media -> {
                        startHlsSegmentDownload(
                            video = video,
                            segments = parseResult.segments,
                            segmentKey = parseResult.key,
                            headers = headers,
                            qualityLabel = video.resolution
                        )
                    }
                    is HlsPlaylistParseResult.Error -> {
                        emitStatus(parseResult.message)
                    }
                }
            }
            return
        }

        val threads = preferences.value.browserDownloadThreads
        val useYtdl = video.source == SniffSource.EXTRACTED ||
            video.extension.equals("mpd", ignoreCase = true)
        val taskId = "gala_${video.id.replace(Regex("[^A-Za-z0-9_]"), "_")}_${System.currentTimeMillis()}"
        _snifferDownloadProgress.update { it + (video.id to 0) }

        viewModelScope.launch {
            val safeName = BrowserSecurityHelper.sanitizeFileName(video.title, video.url, mimeType = video.mimeHint)
            val rowId = browserDao.insertDownload(
                BrowserDownloadEntity(
                    downloadManagerId = -1L,
                    fileName = safeName,
                    url = video.url,
                    mimeType = video.mimeHint,
                    subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER,
                    status = "RUNNING",
                    bytesDownloaded = 0L,
                    totalBytes = video.fileSizeBytes,
                    localUri = "",
                    createdAtMs = System.currentTimeMillis()
                )
            )
            activeTaskTokens[rowId] = (if (useYtdl) DownloadEngineType.YTDL else DownloadEngineType.MULTITHREAD) to taskId
            emitStatus("Downloading ${video.title} ($threads threads) to Downloads/Gala Player")

            val result = if (useYtdl) {
                ytdlManager.downloadMedia(video, taskId, concurrentFragments = threads) { percent ->
                    _snifferDownloadProgress.update { it + (video.id to percent) }
                    _activeDownloadMetrics.update {
                        it + (rowId to DownloadSpeedMetrics(percent = percent, activeThreads = threads))
                    }
                }
            } else {
                val headers = buildSnifferHeaders(video)
                multiThreadDownloader.download(
                    taskId = taskId,
                    url = video.url,
                    fileName = safeName,
                    mimeType = video.mimeHint,
                    headers = headers,
                    threadCount = threads
                ) { metrics ->
                    _snifferDownloadProgress.update { it + (video.id to metrics.percent) }
                    _activeDownloadMetrics.update { it + (rowId to metrics) }
                }
            }

            activeTaskTokens.remove(rowId)
            _activeDownloadMetrics.update { it - rowId }
            _snifferDownloadProgress.update { it - video.id }

            result.onSuccess { info ->
                _downloadedSnifferIds.update { it + video.id }
                browserDao.updateDownloadStatus(
                    id = rowId,
                    status = "COMPLETED",
                    bytes = info.sizeBytes,
                    total = info.sizeBytes,
                    localUri = info.localUri
                )
                val completedEntity = BrowserDownloadEntity(
                    id = rowId,
                    downloadManagerId = -1L,
                    fileName = info.fileName,
                    url = video.url,
                    mimeType = info.mimeType,
                    subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER,
                    status = "COMPLETED",
                    bytesDownloaded = info.sizeBytes,
                    totalBytes = info.sizeBytes,
                    localUri = info.localUri
                )
                if (BrowserSecurityHelper.isAudioDownload(info.fileName, info.mimeType)) {
                    _audioDownloadCompleted.tryEmit(completedEntity)
                    emitStatus("Saved ${info.fileName} to Downloads/Gala Player")
                } else {
                    emitStatus("Downloaded ${info.fileName}")
                }
            }.onFailure { err ->
                browserDao.updateDownloadStatus(
                    id = rowId,
                    status = "FAILED",
                    bytes = 0L,
                    total = video.fileSizeBytes,
                    localUri = ""
                )
                emitStatus(
                    err.localizedMessage?.take(100)?.takeIf { it.isNotBlank() } ?: "Download failed"
                )
            }
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) transform(it) else it }
        }
    }

    private fun emitStatus(message: String) {
        _statusMessage.tryEmit(message)
    }
}
