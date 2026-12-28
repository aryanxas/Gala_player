package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.GalaApplication
import com.example.update.ApkDownloadResult
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateManager
import com.example.update.OtaConfig
import com.example.update.OtaConfigManager
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import java.io.File
import java.util.concurrent.atomic.AtomicReference

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val checkedAtMs: Long) : AppUpdateUiState
    data class NoReleaseYet(val message: String, val releasesPageUrl: String) : AppUpdateUiState
    data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateUiState
    data class Downloading(
        val release: AppReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long? = null
    ) : AppUpdateUiState
    data class Verifying(val release: AppReleaseInfo) : AppUpdateUiState
    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File,
        val needsInstallPermission: Boolean,
        val signatureMismatch: Boolean = false,
        val installedCertShort: String? = null,
        val apkCertShort: String? = null,
        val isSavingToDownloads: Boolean = false,
        val savedToDownloadsPath: String? = null
    ) : AppUpdateUiState
    data class Error(
        val message: String,
        val canRetry: Boolean = true,
        val failedRelease: AppReleaseInfo? = null,
        val releasesPageUrl: String? = null
    ) : AppUpdateUiState
}

class AppUpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GalaApplication
    private val preferences = app.preferences
    private val updateManager = AppUpdateManager(application)

    private val _uiState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val _showDialog = MutableStateFlow(false)
    val showDialog: StateFlow<Boolean> = _showDialog.asStateFlow()

    private var didCheckOnLaunch = false
    private var downloadJob: Job? = null
    private val activeDownloadCall = AtomicReference<Call?>(null)
    private var awaitingPermissionGrant = false

    val otaConfig: StateFlow<OtaConfig> = OtaConfigManager.config

    init {
        OtaConfigManager.loadCached(application)
        viewModelScope.launch(Dispatchers.IO) {
            updateManager.cleanupOldApks()
        }
    }

    private fun isUnmeteredNetwork(): Boolean = runCatching {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    fun checkOnLaunchIfNeeded(isOfflineMode: Boolean) {
        if (didCheckOnLaunch || isOfflineMode) return
        didCheckOnLaunch = true
        viewModelScope.launch {
            val prefs = preferences.getOnce()
            if (!prefs.autoCheckUpdates) return@launch
            if (!AppUpdateManager.isValidRepoSlug(prefs.updateRepoSlug)) return@launch
            checkForUpdates(manual = false, isOfflineMode = isOfflineMode)
        }
    }

    fun checkForUpdates(manual: Boolean, isOfflineMode: Boolean) {
        if (_uiState.value is AppUpdateUiState.Checking ||
            _uiState.value is AppUpdateUiState.Downloading ||
            _uiState.value is AppUpdateUiState.Verifying
        ) return

        viewModelScope.launch {
            val prefs = preferences.getOnce()
            if (isOfflineMode) {
                if (manual) {
                    _uiState.value = AppUpdateUiState.Error(
                        message = "Turn off Offline Mode to check GitHub Releases.",
                        canRetry = false
                    )
                }
                return@launch
            }

            if (!AppUpdateManager.isValidRepoSlug(prefs.updateRepoSlug)) {
                if (manual) {
                    _uiState.value = AppUpdateUiState.Error(
                        message = "Set your GitHub repository (owner/repo) first.",
                        canRetry = false
                    )
                }
                return@launch
            }

            _uiState.value = AppUpdateUiState.Checking
            val now = System.currentTimeMillis()
            // 1. Silently sync dynamic OTA config (gala_config.json) without overriding the trusted repo slug
            val ota = OtaConfigManager.refreshSilently(app, prefs.updateRepoSlug)
            val effectiveSlug = prefs.updateRepoSlug

            // 2. Check GitHub Releases gracefully (supports fallback + pre-releases via OTA config)
            val result = updateManager.checkLatestRelease(
                rawRepoSlug = effectiveSlug,
                currentVersionName = BuildConfig.VERSION_NAME,
                includePrereleases = ota.includePrereleases
            )
            preferences.setLastUpdateCheckMs(now)

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.value = AppUpdateUiState.UpdateAvailable(result.release)
                    val isSkipped = !manual && prefs.skippedVersionTag.equals(result.release.tagName, ignoreCase = true)
                    if (!isSkipped) {
                        if (!manual && prefs.autoCheckUpdates && isUnmeteredNetwork()) {
                            // Silently pre-download verified APK only on unmetered (Wi-Fi) networks
                            startDownload(result.release, showModal = false)
                        } else if (manual) {
                            _showDialog.value = true
                        }
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.value = AppUpdateUiState.UpToDate(now)
                }
                is UpdateCheckResult.NoReleaseYet -> {
                    _uiState.value = if (manual) {
                        AppUpdateUiState.NoReleaseYet(result.message, result.releasesPageUrl)
                    } else {
                        AppUpdateUiState.UpToDate(now)
                    }
                }
                is UpdateCheckResult.Failure -> {
                    _uiState.value = if (manual) {
                        AppUpdateUiState.Error(
                            message = result.message,
                            canRetry = true,
                            releasesPageUrl = result.releasesPageUrl
                        )
                    } else {
                        AppUpdateUiState.Idle
                    }
                }
            }
        }
    }

    fun saveRepoSlug(rawSlug: String): Boolean {
        val normalized = AppUpdateManager.normalizeRepoSlug(rawSlug)
        if (normalized.isNotBlank() && !AppUpdateManager.isValidRepoSlug(normalized)) {
            return false
        }
        viewModelScope.launch {
            preferences.setUpdateRepoSlug(normalized)
            preferences.setSkippedVersionTag("")
            if (_uiState.value is AppUpdateUiState.Error || _uiState.value is AppUpdateUiState.UpToDate) {
                _uiState.value = AppUpdateUiState.Idle
            }
        }
        return true
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoCheckUpdates(enabled)
        }
    }

    fun skipVersion(tag: String) {
        viewModelScope.launch {
            preferences.setSkippedVersionTag(tag)
            _showDialog.value = false
        }
    }

    fun openDialog() {
        val state = _uiState.value
        if (state is AppUpdateUiState.UpdateAvailable ||
            state is AppUpdateUiState.Downloading ||
            state is AppUpdateUiState.Verifying ||
            state is AppUpdateUiState.ReadyToInstall
        ) {
            _showDialog.value = true
        }
    }

    fun dismissDialog() {
        if (_uiState.value !is AppUpdateUiState.Verifying) {
            _showDialog.value = false
        }
    }

    fun startDownload(release: AppReleaseInfo, showModal: Boolean = true) {
        downloadJob?.cancel()
        activeDownloadCall.getAndSet(null)?.cancel()
        if (showModal) _showDialog.value = true
        _uiState.value = AppUpdateUiState.Downloading(
            release = release,
            bytesDownloaded = 0L,
            totalBytes = release.apkSizeBytes,
            speedBytesPerSec = 0L,
            etaSeconds = null
        )

        downloadJob = viewModelScope.launch {
            when (val result = updateManager.downloadApk(
                release = release,
                callRef = activeDownloadCall,
                onProgress = { downloaded, total, speed, etaSeconds ->
                    _uiState.value = AppUpdateUiState.Downloading(
                        release = release,
                        bytesDownloaded = downloaded,
                        totalBytes = total,
                        speedBytesPerSec = speed,
                        etaSeconds = etaSeconds
                    )
                }
            )) {
                is ApkDownloadResult.Success -> {
                    _uiState.value = AppUpdateUiState.Verifying(release)
                    val verified = updateManager.verifySha256(result.file, release.sha256Digest)
                    if (!verified) {
                        result.file.delete()
                        _uiState.value = AppUpdateUiState.Error(
                            message = "APK integrity check (SHA-256) failed. Please retry.",
                            canRetry = true,
                            failedRelease = release
                        )
                    } else {
                        val sigCheck = updateManager.checkApkSignatureMatch(result.file)
                        val needsPerm = !updateManager.canRequestPackageInstalls()
                        _uiState.value = AppUpdateUiState.ReadyToInstall(
                            release = release,
                            apkFile = result.file,
                            needsInstallPermission = needsPerm,
                            signatureMismatch = !sigCheck.matches,
                            installedCertShort = sigCheck.installedCertShort,
                            apkCertShort = sigCheck.apkCertShort
                        )
                    }
                }
                is ApkDownloadResult.Cancelled -> {
                    _uiState.value = AppUpdateUiState.UpdateAvailable(release)
                }
                is ApkDownloadResult.Failure -> {
                    _uiState.value = AppUpdateUiState.Error(
                        message = result.message,
                        canRetry = true,
                        failedRelease = release
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        val current = _uiState.value
        downloadJob?.cancel()
        activeDownloadCall.getAndSet(null)?.cancel()
        if (current is AppUpdateUiState.Downloading) {
            _uiState.value = AppUpdateUiState.UpdateAvailable(current.release)
        }
    }

    fun proceedWithInstall(context: Context): String? {
        val current = _uiState.value as? AppUpdateUiState.ReadyToInstall ?: return null
        if (!current.apkFile.exists()) {
            _uiState.value = AppUpdateUiState.UpdateAvailable(current.release)
            return "Downloaded APK was cleared. Tap Update now to download again."
        }
        if (current.signatureMismatch) {
            return "Update signature could not be verified or does not match the installed app. Save to Downloads and uninstall first if you trust this release."
        }
        return if (!updateManager.canRequestPackageInstalls()) {
            awaitingPermissionGrant = true
            _uiState.value = current.copy(needsInstallPermission = true)
            runCatching {
                context.startActivity(updateManager.buildUnknownSourcesIntent())
            }.exceptionOrNull()?.let {
                "Open Android settings and allow Gala Player to install updates."
            }
        } else {
            awaitingPermissionGrant = false
            _uiState.value = current.copy(needsInstallPermission = false)
            runCatching {
                context.startActivity(updateManager.buildInstallIntent(current.apkFile))
            }.exceptionOrNull()?.let {
                "Could not open Android package installer."
            }
        }
    }

    fun saveUpdateToDownloads(onDone: (String) -> Unit) {
        val current = _uiState.value as? AppUpdateUiState.ReadyToInstall ?: return
        if (current.isSavingToDownloads || !current.apkFile.exists()) return
        _uiState.value = current.copy(isSavingToDownloads = true)
        viewModelScope.launch {
            updateManager.saveApkToDownloads(current.apkFile, current.release.apkName)
                .onSuccess { savedPath ->
                    val latest = _uiState.value as? AppUpdateUiState.ReadyToInstall
                    if (latest != null && latest.apkFile == current.apkFile) {
                        _uiState.value = latest.copy(
                            isSavingToDownloads = false,
                            savedToDownloadsPath = savedPath
                        )
                    }
                    onDone("Saved to $savedPath")
                }
                .onFailure { err ->
                    val latest = _uiState.value as? AppUpdateUiState.ReadyToInstall
                    if (latest != null && latest.apkFile == current.apkFile) {
                        _uiState.value = latest.copy(isSavingToDownloads = false)
                    }
                    onDone(err.message ?: "Could not save APK to Downloads.")
                }
        }
    }

    fun uninstallCurrentVersion(context: Context): String? {
        return runCatching {
            context.startActivity(updateManager.buildUninstallIntent())
        }.exceptionOrNull()?.let {
            "Could not open Android uninstall dialog."
        }
    }

    fun onHostResumed(context: Context) {
        val current = _uiState.value as? AppUpdateUiState.ReadyToInstall ?: return
        if (awaitingPermissionGrant && !current.signatureMismatch && updateManager.canRequestPackageInstalls()) {
            awaitingPermissionGrant = false
            _uiState.value = current.copy(needsInstallPermission = false)
            proceedWithInstall(context)
        }
    }

    override fun onCleared() {
        activeDownloadCall.getAndSet(null)?.cancel()
        super.onCleared()
    }
}
