package com.example.ui.viewmodel

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.GalaApplication
import com.example.browser.FastDownloadEngine
import com.example.browser.LiveDownloadState
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.BrowserShortcutEntity
import com.example.data.preferences.GalaPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Context
import com.example.browser.BrowserTabSnapshotCache
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class BrowserTabState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecret: Boolean = false,
    val parentTabId: String? = null,
    val isRedirectedTab: Boolean = false
)

/**
 * Clean, extractor-free browser state manager.
 * Manages regular and secret tabs, Room-backed Speed Dial bookmarks, browsing history,
 * multi-threaded HTTP Range downloads via [FastDownloadEngine], and standard WebView settings.
 * Contains no video/audio extractors, sniffers, or download circumvention logic.
 */
class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GalaApplication
    private val dao = app.database.browserDao()
    private val prefsRepo = app.preferences
    private val downloadEngine = FastDownloadEngine(application, dao)

    val preferences: StateFlow<GalaPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GalaPreferences())

    val shortcuts: StateFlow<List<BrowserShortcutEntity>> = dao.observeAllShortcuts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<BrowserHistoryEntity>> = dao.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<BrowserDownloadEntity>> = dao.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val liveDownloadStates: StateFlow<Map<Long, LiveDownloadState>> = downloadEngine.liveStates

    private val tabPrefs = application.getSharedPreferences("gala_browser_tabs_prefs", Context.MODE_PRIVATE)

    private val initialTabsAndActive: Pair<List<BrowserTabState>, String> = loadPersistedTabs()

    private val _tabs = MutableStateFlow(initialTabsAndActive.first)
    val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTabsAndActive.second)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val tabSnapshotVersion: StateFlow<Int> = BrowserTabSnapshotCache.version

    init {
        BrowserTabSnapshotCache.preloadFromDisk(
            application,
            initialTabsAndActive.first.filterNot { it.isSecret }.map { it.id }
        )
    }

    private fun loadPersistedTabs(): Pair<List<BrowserTabState>, String> {
        val raw = tabPrefs.getString("tabs_json", null)
        val savedActiveId = tabPrefs.getString("active_tab_id", null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val url = obj.optString("url").orEmpty()
                        val title = obj.optString("title").ifBlank { "New Tab" }
                        add(
                            BrowserTabState(
                                id = id,
                                title = title,
                                url = url,
                                progress = 0,
                                isLoading = false,
                                isSecret = false
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) {
                val active = parsed.firstOrNull { it.id == savedActiveId }?.id ?: parsed.first().id
                return parsed to active
            }
        }
        val fresh = BrowserTabState()
        return listOf(fresh) to fresh.id
    }

    private fun persistNormalTabsAsync() {
        val normalTabs = _tabs.value.filterNot { it.isSecret }
        val activeId = _activeTabId.value
        val arr = JSONArray()
        for (tab in normalTabs) {
            arr.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("title", tab.title)
                    .put("url", tab.url)
            )
        }
        tabPrefs.edit()
            .putString("tabs_json", arr.toString())
            .putString("active_tab_id", activeId)
            .apply()
    }

    private val _pendingUrl = MutableStateFlow<Pair<String, Long>?>(null)
    val pendingUrl: StateFlow<Pair<String, Long>?> = _pendingUrl.asStateFlow()

    private val _autoScrollEnabled = MutableStateFlow(false)
    val autoScrollEnabled: StateFlow<Boolean> = _autoScrollEnabled.asStateFlow()

    private val _autoScrollPaused = MutableStateFlow(false)
    val autoScrollPaused: StateFlow<Boolean> = _autoScrollPaused.asStateFlow()

    private val _autoScrollSpeed = MutableStateFlow(1.0f)
    val autoScrollSpeed: StateFlow<Float> = _autoScrollSpeed.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _toolbarCollapsed = MutableStateFlow(false)
    val toolbarCollapsed: StateFlow<Boolean> = _toolbarCollapsed.asStateFlow()

    private val _showDimmerOverlay = MutableStateFlow(false)
    val showDimmerOverlay: StateFlow<Boolean> = _showDimmerOverlay.asStateFlow()

    private val blockedCounters = ConcurrentHashMap<String, AtomicInteger>()
    private val totalBlockedCounter = AtomicInteger(0)

    private val _blockedCountByTab = MutableStateFlow<Map<String, Int>>(emptyMap())
    val blockedCountByTab: StateFlow<Map<String, Int>> = _blockedCountByTab.asStateFlow()

    private val _blockedEventsByTab = MutableStateFlow<Map<String, List<com.example.browser.BlockedEvent>>>(emptyMap())
    val blockedEventsByTab: StateFlow<Map<String, List<com.example.browser.BlockedEvent>>> = _blockedEventsByTab.asStateFlow()

    private val _totalBlockedCount = MutableStateFlow(0)
    val totalBlockedCount: StateFlow<Int> = _totalBlockedCount.asStateFlow()

    private val _recentlyClosedTabs = MutableStateFlow<List<com.example.browser.ClosedTabEntry>>(emptyList())
    val recentlyClosedTabs: StateFlow<List<com.example.browser.ClosedTabEntry>> = _recentlyClosedTabs.asStateFlow()

    private val _lastClosedTabForUndo = MutableStateFlow<com.example.browser.ClosedTabEntry?>(null)
    val lastClosedTabForUndo: StateFlow<com.example.browser.ClosedTabEntry?> = _lastClosedTabForUndo.asStateFlow()

    private val _findInPageState = MutableStateFlow(com.example.browser.FindInPageState())
    val findInPageState: StateFlow<com.example.browser.FindInPageState> = _findInPageState.asStateFlow()

    private val _readerModeState = MutableStateFlow(com.example.browser.ReaderModeState())
    val readerModeState: StateFlow<com.example.browser.ReaderModeState> = _readerModeState.asStateFlow()

    private val _detectedMediaByTab = MutableStateFlow<Map<String, List<com.example.browser.SniffedMediaItem>>>(emptyMap())
    val detectedMediaByTab: StateFlow<Map<String, List<com.example.browser.SniffedMediaItem>>> = _detectedMediaByTab.asStateFlow()

    val activeTab: BrowserTabState
        get() = _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: _tabs.value.first()

    fun resolveInputToUrl(raw: String, searchEngineTemplate: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        return when {
            lower.startsWith("javascript:") ||
                lower.startsWith("file:") ||
                lower.startsWith("content:") ||
                lower.startsWith("data:") ||
                lower.startsWith("blob:") -> ""
            lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
            !trimmed.contains(" ") && trimmed.contains(".") && !trimmed.startsWith(".") -> "https://$trimmed"
            else -> {
                val base = searchEngineTemplate.ifBlank { "https://www.google.com/search?q=" }
                val encoded = runCatching { URLEncoder.encode(trimmed, "UTF-8") }.getOrDefault(trimmed)
                "$base$encoded"
            }
        }
    }

    fun requestLoadUrl(url: String) {
        if (url.isBlank()) return
        val tabId = _activeTabId.value
        val wasBlank = activeTab.url.isBlank()
        updateTab(tabId) { it.copy(url = url, isLoading = true, progress = 10) }
        // When opening from the blank start page, the newly created WebView loads initialUrl once.
        // Only emit pendingUrl when navigating within an already-active WebView (including same-URL reloads).
        if (!wasBlank) {
            _pendingUrl.value = url to System.nanoTime()
        }
    }

    fun clearPendingUrl() {
        _pendingUrl.value = null
    }

    fun forceStopLoading(tabId: String) {
        updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
    }

    fun goHome() {
        val tabId = _activeTabId.value
        BrowserTabSnapshotCache.remove(app, tabId)
        updateTab(tabId) {
            it.copy(
                title = if (it.isSecret) "Secret Tab" else "New Tab",
                url = "",
                progress = 0,
                isLoading = false,
                canGoBack = false,
                canGoForward = false
            )
        }
        persistNormalTabsAsync()
    }

    fun newTab(
        initialUrl: String = "",
        isSecret: Boolean = false,
        parentTabId: String? = null,
        isRedirectedTab: Boolean = false
    ) {
        val tab = BrowserTabState(
            title = if (isSecret) "Secret Tab" else "New Tab",
            url = initialUrl,
            isLoading = initialUrl.isNotBlank(),
            progress = if (initialUrl.isNotBlank()) 10 else 0,
            isSecret = isSecret,
            parentTabId = parentTabId,
            isRedirectedTab = isRedirectedTab
        )
        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        if (!isSecret) persistNormalTabsAsync()
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            if (_tabs.value.firstOrNull { it.id == tabId }?.isSecret == false) {
                persistNormalTabsAsync()
            }
        }
    }

    fun reorderTabs(fromTabId: String, toTabId: String) {
        if (fromTabId == toTabId) return
        var moved = false
        _tabs.update { list ->
            val fromIndex = list.indexOfFirst { it.id == fromTabId }
            val toIndex = list.indexOfFirst { it.id == toTabId }
            if (fromIndex == -1 || toIndex == -1 || fromIndex == toIndex) return@update list
            if (list[fromIndex].isSecret != list[toIndex].isSecret) return@update list
            val mutable = list.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            moved = true
            mutable
        }
        if (moved) {
            persistNormalTabsAsync()
        }
    }

    fun closeTab(tabId: String) {
        val closing = _tabs.value.firstOrNull { it.id == tabId }
        val current = _tabs.value
        blockedCounters.remove(tabId)
        _blockedCountByTab.update { it - tabId }
        _blockedEventsByTab.update { it - tabId }
        BrowserTabSnapshotCache.remove(app, tabId)
        // Push normal (non-private) tabs with a loaded URL onto the Recently Closed stack
        if (closing != null && !closing.isSecret && closing.url.isNotBlank()) {
            val closedEntry = com.example.browser.ClosedTabEntry(
                id = closing.id,
                title = closing.title.ifBlank { com.example.browser.BrowserShieldsPolicy.displayDomain(closing.url) },
                url = closing.url
            )
            _recentlyClosedTabs.update { com.example.browser.BrowserShieldsPolicy.pushClosedTab(it, closedEntry) }
            _lastClosedTabForUndo.value = closedEntry
        }
        val wasLastPrivate = closing?.isSecret == true && current.count { it.isSecret } <= 1
        if (current.size <= 1) {
            if (closing?.isSecret == true) {
                val fresh = BrowserTabState(isSecret = false)
                _tabs.value = listOf(fresh)
                _activeTabId.value = fresh.id
            } else {
                goHome()
            }
            if (wasLastPrivate) clearPrivateSessionData()
            persistNormalTabsAsync()
            return
        }
        val nextList = current.filterNot { it.id == tabId }
        _tabs.value = nextList
        if (_activeTabId.value == tabId) {
            _activeTabId.value = nextList.last().id
        }
        if (wasLastPrivate) clearPrivateSessionData()
        persistNormalTabsAsync()
    }

    /**
     * Deletes a redirected child tab cleanly (no Recently Closed / Undo clutter),
     * wipes its URL from browsing history, and returns straight to the original parent tab.
     */
    fun dismissRedirectedTabAndReturn(tabId: String, extraUrlsToDelete: List<String> = emptyList()) {
        val closing = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val urlsToWipe = (extraUrlsToDelete + closing.url).filter { it.isNotBlank() }.distinct()
        if (urlsToWipe.isNotEmpty()) {
            deleteHistoryByUrls(urlsToWipe)
        }
        blockedCounters.remove(tabId)
        _blockedCountByTab.update { it - tabId }
        _blockedEventsByTab.update { it - tabId }
        _detectedMediaByTab.update { it - tabId }
        BrowserTabSnapshotCache.remove(app, tabId)

        val current = _tabs.value
        val wasLastPrivate = closing.isSecret && current.count { it.isSecret } <= 1
        val nextList = current.filterNot { it.id == tabId }
        if (nextList.isEmpty()) {
            val fresh = BrowserTabState(isSecret = false)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            val returnTarget = closing.parentTabId?.takeIf { pid -> nextList.any { it.id == pid } }
                ?: nextList.last().id
            _tabs.value = nextList
            _activeTabId.value = returnTarget
        }
        if (wasLastPrivate) clearPrivateSessionData()
        persistNormalTabsAsync()
    }

    fun restoreClosedTab(entryId: String? = null) {
        val target = if (entryId != null) {
            _recentlyClosedTabs.value.firstOrNull { it.id == entryId }
        } else {
            _lastClosedTabForUndo.value ?: _recentlyClosedTabs.value.firstOrNull()
        } ?: return
        _recentlyClosedTabs.update { list -> list.filterNot { it.id == target.id } }
        if (_lastClosedTabForUndo.value?.id == target.id) {
            _lastClosedTabForUndo.value = null
        }
        newTab(initialUrl = target.url, isSecret = false)
    }

    fun dismissUndoCloseTab() {
        _lastClosedTabForUndo.value = null
    }

    fun clearRecentlyClosedTabs() {
        _recentlyClosedTabs.value = emptyList()
        _lastClosedTabForUndo.value = null
    }

    fun closeAllPrivateTabs() {
        closeAllTabs(secretOnly = true)
        clearPrivateSessionData()
    }

    private fun clearPrivateSessionData() {
        runCatching { WebStorage.getInstance().deleteAllData() }
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeSessionCookies(null)
        }
    }

    fun closeAllTabs(secretOnly: Boolean? = null) {
        val removedIds = when (secretOnly) {
            true -> _tabs.value.filter { it.isSecret }.map { it.id }
            false -> _tabs.value.filterNot { it.isSecret }.map { it.id }
            null -> _tabs.value.map { it.id }
        }
        BrowserTabSnapshotCache.clearAll(app, removedIds)
        _blockedEventsByTab.update { map -> map - removedIds.toSet() }
        _detectedMediaByTab.update { map -> map - removedIds.toSet() }
        val remaining = when (secretOnly) {
            true -> _tabs.value.filterNot { it.isSecret }
            false -> _tabs.value.filter { it.isSecret }
            null -> emptyList()
        }
        if (remaining.isEmpty()) {
            val fresh = BrowserTabState()
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (remaining.none { it.id == _activeTabId.value }) {
                _activeTabId.value = remaining.last().id
            }
        }
        persistNormalTabsAsync()
    }

    fun updateTabState(
        tabId: String,
        title: String? = null,
        url: String? = null,
        progress: Int? = null,
        isLoading: Boolean? = null,
        canGoBack: Boolean? = null,
        canGoForward: Boolean? = null,
        allowBlankTitle: Boolean = false
    ) {
        var shouldPersist = false
        updateTab(tabId) { tab ->
            val nextTitle = when {
                title == null -> tab.title
                title.isNotBlank() -> title
                allowBlankTitle -> (url ?: tab.url)
                    .takeIf { it.isNotBlank() }
                    ?.let { android.net.Uri.parse(it).host?.removePrefix("www.") ?: it }
                    ?: if (tab.isSecret) "Secret Tab" else "New Tab"
                else -> tab.title
            }
            val nextUrl = url ?: tab.url
            if (!tab.isSecret && (nextUrl != tab.url || nextTitle != tab.title)) {
                shouldPersist = true
            }
            tab.copy(
                title = nextTitle,
                url = nextUrl,
                progress = progress ?: tab.progress,
                isLoading = isLoading ?: tab.isLoading,
                canGoBack = canGoBack ?: tab.canGoBack,
                canGoForward = canGoForward ?: tab.canGoForward
            )
        }
        if (shouldPersist) {
            persistNormalTabsAsync()
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTabState) -> BrowserTabState) {
        _tabs.update { list -> list.map { if (it.id == tabId) transform(it) else it } }
    }

    fun recordHistory(tabId: String, title: String, url: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (tab.isSecret) return
        if (url.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) return
        viewModelScope.launch(Dispatchers.IO) {
            val latest = dao.getLatestHistoryOnce()
            if (latest?.url == url) return@launch
            dao.insertHistory(
                BrowserHistoryEntity(
                    title = title.ifBlank { url },
                    url = url
                )
            )
            dao.pruneHistoryToLimit(500)
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteHistoryItem(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) { dao.clearAllHistory() }
        BrowserTabSnapshotCache.clearAll(app)
    }

    fun deleteHistoryItems(ids: List<Long>) {
        if (ids.isEmpty()) return
        val urlsToDrop = history.value.filter { it.id in ids }.map { it.url }
        viewModelScope.launch(Dispatchers.IO) {
            ids.forEach { dao.deleteHistoryItem(it) }
        }
        BrowserTabSnapshotCache.removeHistoryUrls(app, urlsToDrop)
    }

    fun deleteHistoryByUrls(urls: List<String>) {
        val clean = urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            clean.forEach { dao.deleteHistoryByUrl(it) }
        }
        BrowserTabSnapshotCache.removeHistoryUrls(app, clean)
    }

    fun sanitizeDownloadFileName(raw: String): String {
        val base = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*]"), "_")
            .replace("..", "_")
            .trim()
            .trim('.')
        return base.ifBlank { "download_${System.currentTimeMillis()}" }.take(120)
    }

    fun enqueueDownload(
        url: String,
        suggestedFileName: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        contentLengthHint: Long = -1L,
        threadCount: Int = preferences.value.browserDownloadThreads
    ) {
        downloadEngine.enqueue(
            url = url,
            suggestedFileName = suggestedFileName,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            userAgent = userAgent,
            referer = referer,
            cookies = cookies,
            contentLengthHint = contentLengthHint,
            threadCount = threadCount
        )
    }

    fun pauseDownload(dbId: Long) {
        downloadEngine.pause(dbId)
    }

    fun resumeDownload(dbId: Long, threadCount: Int = preferences.value.browserDownloadThreads) {
        downloadEngine.resume(dbId, threadCount)
    }

    fun retryDownload(dbId: Long, threadCount: Int = preferences.value.browserDownloadThreads) {
        downloadEngine.retry(dbId, threadCount)
    }

    fun cancelDownload(dbId: Long, deleteFile: Boolean = true) {
        downloadEngine.cancel(dbId, deleteFile)
    }

    fun deleteDownload(entity: BrowserDownloadEntity, deleteFile: Boolean = true) {
        downloadEngine.delete(entity, deleteFile)
    }

    fun clearCompletedDownloads(deleteFiles: Boolean = false) {
        downloadEngine.clearCompleted(deleteFiles)
    }

    fun deleteDownloadRecord(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteDownloadRecord(id) }
    }

    fun clearAllDownloadRecords() {
        viewModelScope.launch(Dispatchers.IO) { dao.clearAllDownloadRecords() }
    }

    fun toggleBookmark(title: String, url: String) {
        if (url.isBlank()) return
        val normalized = url.trimEnd('/')
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.findShortcutByUrl(url) ?: dao.findShortcutByUrl(normalized)
            if (existing != null) {
                dao.deleteShortcutById(existing.id)
            } else {
                val nextOrder = (dao.getMaxShortcutSortOrder() ?: -1) + 1
                dao.upsertShortcut(
                    BrowserShortcutEntity(
                        id = "bm_${UUID.randomUUID()}",
                        title = title.ifBlank { url.removePrefix("https://").removePrefix("http://").take(24) },
                        url = url,
                        accentHex = 0xFF00E5FF,
                        sortOrder = nextOrder,
                        isSpeedDial = true
                    )
                )
            }
        }
    }

    fun addShortcut(title: String, rawUrl: String, onDuplicate: (() -> Unit)? = null) {
        val url = resolveInputToUrl(rawUrl, preferences.value.browserSearchEngine)
        if (url.isBlank()) return
        val normalized = url.trimEnd('/')
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.findShortcutByUrl(url) ?: dao.findShortcutByUrl(normalized)
            if (existing != null) {
                if (onDuplicate != null) {
                    withContext(Dispatchers.Main) { onDuplicate() }
                }
                return@launch
            }
            val nextOrder = (dao.getMaxShortcutSortOrder() ?: -1) + 1
            dao.upsertShortcut(
                BrowserShortcutEntity(
                    id = "sc_${UUID.randomUUID()}",
                    title = title.ifBlank { url.removePrefix("https://").removePrefix("http://").take(20) },
                    url = url,
                    accentHex = 0xFF00E5FF,
                    sortOrder = nextOrder,
                    isSpeedDial = true
                )
            )
        }
    }

    fun deleteShortcut(id: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteShortcutById(id) }
    }

    fun translateCurrentTab() {
        val currentUrl = activeTab.url
        if (currentUrl.isBlank() || (!currentUrl.startsWith("http://") && !currentUrl.startsWith("https://"))) return
        val encoded = runCatching { URLEncoder.encode(currentUrl, "UTF-8") }.getOrDefault(currentUrl)
        requestLoadUrl("https://translate.google.com/translate?sl=auto&tl=en&u=$encoded")
    }

    fun toggleAutoScroll() {
        val next = !_autoScrollEnabled.value
        _autoScrollEnabled.value = next
        if (!next) _autoScrollPaused.value = false
    }

    fun setAutoScrollEnabled(enabled: Boolean) {
        _autoScrollEnabled.value = enabled
        if (!enabled) _autoScrollPaused.value = false
    }

    fun toggleAutoScrollPaused() {
        _autoScrollPaused.update { !it }
    }

    fun setAutoScrollPaused(paused: Boolean) {
        _autoScrollPaused.value = paused
    }

    fun setAutoScrollSpeed(speed: Float) {
        val normalized = when {
            speed < -0.05f -> -1.0f
            kotlin.math.abs(speed) <= 0.05f -> 0.0f
            else -> (kotlin.math.round(speed.coerceIn(0.1f, 3.0f) * 10f) / 10f)
        }
        _autoScrollSpeed.value = normalized
    }

    fun setFullscreen(enabled: Boolean) {
        _isFullscreen.value = enabled
    }

    fun setToolbarCollapsed(collapsed: Boolean) {
        _toolbarCollapsed.value = collapsed
    }

    fun setShowDimmerOverlay(show: Boolean) {
        _showDimmerOverlay.value = show
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserDarkModeEnabled(enabled) }
    }

    fun setDesktopSite(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserDesktopSiteDefault(enabled) }
    }

    fun setKeepAwake(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserKeepAwake(enabled) }
    }

    fun setRotationLocked(locked: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserRotationLocked(locked) }
    }

    fun setBrightness(level: Float) {
        viewModelScope.launch { prefsRepo.setBrowserBrightness(level.coerceIn(0.20f, 1.0f)) }
    }

    fun setShieldsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserShieldsEnabled(enabled) }
    }

    fun setShieldsEnabledForHost(host: String, enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserShieldsHostEnabled(host, enabled) }
    }

    fun setShieldsLevel(level: com.example.browser.ShieldsLevel) {
        viewModelScope.launch { prefsRepo.setBrowserShieldsLevel(level) }
    }

    fun setSiteShieldsOverride(host: String, level: com.example.browser.ShieldsLevel?) {
        viewModelScope.launch { prefsRepo.setBrowserSiteShieldsOverride(host, level) }
    }

    fun toggleShieldsHostAllowlist(host: String) {
        viewModelScope.launch { prefsRepo.toggleBrowserShieldsHostAllowlist(host) }
    }

    fun setBottomToolbar(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserBottomToolbar(enabled) }
    }

    fun setForceDarkWeb(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBrowserForceDarkWeb(enabled) }
    }

    // Find in Page controls
    fun openFindInPage() {
        _findInPageState.update { it.copy(isOpen = true) }
    }

    fun updateFindQuery(query: String) {
        _findInPageState.update { it.copy(query = query, activeMatch = 0, totalMatches = 0) }
    }

    fun updateFindMatches(activeMatchOrdinal: Int, numberOfMatches: Int) {
        _findInPageState.update {
            it.copy(
                activeMatch = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
                totalMatches = numberOfMatches
            )
        }
    }

    fun closeFindInPage() {
        _findInPageState.value = com.example.browser.FindInPageState()
    }

    // Reader Mode controls
    fun startReaderModeLoading() {
        _readerModeState.update {
            it.copy(isOpen = true, isLoading = true, errorMessage = null)
        }
    }

    fun setReaderModeArticle(title: String, byline: String, paragraphs: List<String>) {
        val mins = com.example.browser.BrowserShieldsPolicy.estimateReadingMinutes(paragraphs)
        _readerModeState.update {
            it.copy(
                isOpen = true,
                isLoading = false,
                title = title,
                byline = byline,
                readingMinutes = mins,
                paragraphs = paragraphs,
                errorMessage = if (paragraphs.isEmpty()) "No readable article text found on this page." else null
            )
        }
    }

    fun setReaderModeError(message: String) {
        _readerModeState.update {
            it.copy(isOpen = true, isLoading = false, errorMessage = message)
        }
    }

    fun setReaderTheme(theme: com.example.browser.ReaderTheme) {
        _readerModeState.update { it.copy(theme = theme) }
    }

    fun adjustReaderFontSize(deltaSp: Int) {
        _readerModeState.update { it.copy(fontSizeSp = (it.fontSizeSp + deltaSp).coerceIn(13, 26)) }
    }

    fun closeReaderMode() {
        _readerModeState.update { it.copy(isOpen = false, isLoading = false, errorMessage = null) }
    }

    fun recordBlockedRequest(
        tabId: String,
        host: String = "",
        reason: com.example.browser.BlockedReason = com.example.browser.BlockedReason.AD_TRACKER,
        url: String = ""
    ) {
        val nextTabCount = blockedCounters.computeIfAbsent(tabId) { AtomicInteger(0) }.incrementAndGet()
        val nextTotal = totalBlockedCounter.incrementAndGet()
        _blockedCountByTab.update { it + (tabId to nextTabCount) }
        _totalBlockedCount.value = nextTotal
        if (host.isNotBlank()) {
            val evt = com.example.browser.BlockedEvent(host = host, reason = reason, url = url)
            _blockedEventsByTab.update { map ->
                map + (tabId to com.example.browser.BrowserShieldsPolicy.appendBlockedEvent(map[tabId].orEmpty(), evt))
            }
        }
    }

    fun resetBlockedCount(tabId: String) {
        blockedCounters[tabId]?.set(0)
        _blockedCountByTab.update { if (it[tabId] == 0) it else it + (tabId to 0) }
        _blockedEventsByTab.update { it - tabId }
    }

    fun recordDetectedMedia(
        tabId: String,
        url: String,
        pageTitle: String,
        pageUrl: String,
        mimeTypeHint: String? = null,
        resolutionHint: String = ""
    ) {
        val item = com.example.browser.BrowserMediaSniffer.buildSniffedItem(
            url = url,
            pageTitle = pageTitle,
            pageUrl = pageUrl,
            mimeTypeHint = mimeTypeHint,
            resolutionHint = resolutionHint
        ) ?: return
        _detectedMediaByTab.update { map ->
            val current = map[tabId].orEmpty()
            val merged = com.example.browser.BrowserMediaSniffer.mergeUnique(current, item)
            if (merged === current) map else map + (tabId to merged)
        }
    }

    fun clearDetectedMediaForTab(tabId: String) {
        _detectedMediaByTab.update { if (it.containsKey(tabId)) it - tabId else it }
    }

    fun setSearchEngine(template: String) {
        viewModelScope.launch { prefsRepo.setBrowserSearchEngine(template) }
    }

    fun setDownloadThreads(threads: Int) {
        viewModelScope.launch { prefsRepo.setBrowserDownloadThreads(threads.coerceIn(1, 16)) }
    }

    @Suppress("DEPRECATION")
    fun clearBrowsingData() {
        viewModelScope.launch(Dispatchers.IO) { dao.clearAllHistory() }
        runCatching { WebStorage.getInstance().deleteAllData() }
        runCatching {
            val db = WebViewDatabase.getInstance(app)
            db.clearHttpAuthUsernamePassword()
            db.clearFormData()
        }
        clearCookies()
    }

    fun clearCookies() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { cm.flush() }
                }
            }
        }
    }

    override fun onCleared() {
        downloadEngine.shutdown()
        super.onCleared()
    }
}
