package com.example.ui.viewmodel

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.GalaApplication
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
import java.net.URLEncoder
import java.util.UUID

data class BrowserTabState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecret: Boolean = false
)

/**
 * Clean, extractor-free browser state manager.
 * Manages regular and secret tabs, Room-backed Speed Dial bookmarks, browsing history,
 * download records, and standard WebView settings.
 * Contains no video/audio extractors, sniffers, or download circumvention logic.
 */
class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GalaApplication
    private val dao = app.database.browserDao()
    private val prefsRepo = app.preferences

    val preferences: StateFlow<GalaPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GalaPreferences())

    val shortcuts: StateFlow<List<BrowserShortcutEntity>> = dao.observeAllShortcuts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<BrowserHistoryEntity>> = dao.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<BrowserDownloadEntity>> = dao.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _tabs = MutableStateFlow(listOf(BrowserTabState()))
    val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(_tabs.value.first().id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _pendingUrl = MutableStateFlow<Pair<String, Long>?>(null)
    val pendingUrl: StateFlow<Pair<String, Long>?> = _pendingUrl.asStateFlow()

    private val _autoScrollEnabled = MutableStateFlow(false)
    val autoScrollEnabled: StateFlow<Boolean> = _autoScrollEnabled.asStateFlow()

    private val _autoScrollSpeed = MutableStateFlow(1.0f)
    val autoScrollSpeed: StateFlow<Float> = _autoScrollSpeed.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _toolbarCollapsed = MutableStateFlow(false)
    val toolbarCollapsed: StateFlow<Boolean> = _toolbarCollapsed.asStateFlow()

    private val _showDimmerOverlay = MutableStateFlow(false)
    val showDimmerOverlay: StateFlow<Boolean> = _showDimmerOverlay.asStateFlow()

    val activeTab: BrowserTabState
        get() = _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: _tabs.value.first()

    fun resolveInputToUrl(raw: String, searchEngineTemplate: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        return when {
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
        updateTab(tabId) { it.copy(url = url, isLoading = true, progress = 10) }
        _pendingUrl.value = url to System.currentTimeMillis()
    }

    fun clearPendingUrl() {
        _pendingUrl.value = null
    }

    fun goHome() {
        val tabId = _activeTabId.value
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
    }

    fun newTab(initialUrl: String = "", isSecret: Boolean = false) {
        val tab = BrowserTabState(
            title = if (isSecret) "Secret Tab" else "New Tab",
            url = initialUrl,
            isSecret = isSecret
        )
        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        if (initialUrl.isNotBlank()) {
            _pendingUrl.value = initialUrl to System.currentTimeMillis()
        }
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        val closing = _tabs.value.firstOrNull { it.id == tabId }
        val current = _tabs.value
        if (current.size <= 1) {
            if (closing?.isSecret == true) {
                val fresh = BrowserTabState(isSecret = false)
                _tabs.value = listOf(fresh)
                _activeTabId.value = fresh.id
            } else {
                goHome()
            }
            return
        }
        val nextList = current.filterNot { it.id == tabId }
        _tabs.value = nextList
        if (_activeTabId.value == tabId) {
            _activeTabId.value = nextList.last().id
        }
    }

    fun closeAllTabs(secretOnly: Boolean? = null) {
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
    }

    fun updateTabState(
        tabId: String,
        title: String? = null,
        url: String? = null,
        progress: Int? = null,
        isLoading: Boolean? = null,
        canGoBack: Boolean? = null,
        canGoForward: Boolean? = null
    ) {
        updateTab(tabId) { tab ->
            tab.copy(
                title = title?.takeIf { it.isNotBlank() } ?: tab.title,
                url = url ?: tab.url,
                progress = progress ?: tab.progress,
                isLoading = isLoading ?: tab.isLoading,
                canGoBack = canGoBack ?: tab.canGoBack,
                canGoForward = canGoForward ?: tab.canGoForward
            )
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
            dao.insertHistory(
                BrowserHistoryEntity(
                    title = title.ifBlank { url },
                    url = url
                )
            )
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteHistoryItem(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) { dao.clearAllHistory() }
    }

    fun deleteDownloadRecord(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteDownloadRecord(id) }
    }

    fun clearAllDownloadRecords() {
        viewModelScope.launch(Dispatchers.IO) { dao.clearAllDownloadRecords() }
    }

    fun toggleBookmark(title: String, url: String) {
        if (url.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.findShortcutByUrl(url)
            if (existing != null) {
                dao.deleteShortcutById(existing.id)
            } else {
                val count = dao.getAllShortcutsOnce().size
                dao.upsertShortcut(
                    BrowserShortcutEntity(
                        id = "bm_${UUID.randomUUID()}",
                        title = title.ifBlank { url.removePrefix("https://").removePrefix("http://").take(24) },
                        url = url,
                        accentHex = 0xFF00E5FF,
                        sortOrder = count,
                        isSpeedDial = true
                    )
                )
            }
        }
    }

    fun addShortcut(title: String, rawUrl: String) {
        val url = resolveInputToUrl(rawUrl, preferences.value.browserSearchEngine)
        if (url.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val count = dao.getAllShortcutsOnce().size
            dao.upsertShortcut(
                BrowserShortcutEntity(
                    id = "sc_${UUID.randomUUID()}",
                    title = title.ifBlank { url.removePrefix("https://").removePrefix("http://").take(20) },
                    url = url,
                    accentHex = 0xFF00E5FF,
                    sortOrder = count,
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
        _autoScrollEnabled.update { !it }
    }

    fun setAutoScrollEnabled(enabled: Boolean) {
        _autoScrollEnabled.value = enabled
    }

    fun setAutoScrollSpeed(speed: Float) {
        _autoScrollSpeed.value = speed.coerceIn(0.4f, 4.0f)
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

    fun setSearchEngine(template: String) {
        viewModelScope.launch { prefsRepo.setBrowserSearchEngine(template) }
    }

    fun setDownloadThreads(threads: Int) {
        viewModelScope.launch { prefsRepo.setBrowserDownloadThreads(threads.coerceIn(1, 16)) }
    }

    fun clearBrowsingData() {
        viewModelScope.launch(Dispatchers.IO) { dao.clearAllHistory() }
        clearCookies()
    }

    fun clearCookies() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
    }
}
