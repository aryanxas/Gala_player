package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.preferences.GalaPreferences
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.AppUpdateUiState
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateManager
import com.example.update.OtaConfigManager

@Composable
fun StudioAppUpdatesCard(
    preferences: GalaPreferences,
    updateState: AppUpdateUiState,
    onCheckUpdates: () -> Unit,
    onOpenAvailableUpdate: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onShowHelp: (() -> Unit)? = null
) {
    val atm = LocalGalaAtmosphere.current
    val uriHandler = LocalUriHandler.current
    val otaConfig by OtaConfigManager.config.collectAsStateWithLifecycle()
    val isChecking = updateState is AppUpdateUiState.Checking
    val isDownloading = updateState is AppUpdateUiState.Downloading || updateState is AppUpdateUiState.Verifying
    val hasActionableUpdate = updateState is AppUpdateUiState.UpdateAvailable ||
        updateState is AppUpdateUiState.Downloading ||
        updateState is AppUpdateUiState.Verifying ||
        updateState is AppUpdateUiState.ReadyToInstall

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = atm.surfaceCard,
        border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = atm.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "App Update",
                    style = MaterialTheme.typography.titleLarge,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = atm.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (onShowHelp != null) {
                    IconButton(
                        onClick = onShowHelp,
                        modifier = Modifier.testTag("help_app_updates")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = "About App Update",
                            tint = atm.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Optional non-blocking remote OTA notice from gala_config.json
            if (otaConfig.announcement.isNotBlank()) {
                FormattedText(
                    text = otaConfig.announcement,
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary
                )
            }

            // Minimal status readout only when relevant
            when (updateState) {
                is AppUpdateUiState.Checking -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = atm.primary)
                        Text("Checking…", style = MaterialTheme.typography.bodySmall, color = atm.primary)
                    }
                }
                is AppUpdateUiState.UpToDate -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = atm.primary, modifier = Modifier.size(16.dp))
                        Text("Up to date · OTA synced", style = MaterialTheme.typography.bodySmall, color = atm.primary)
                    }
                }
                is AppUpdateUiState.NoReleaseYet -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = atm.primary, modifier = Modifier.size(16.dp))
                            Text(updateState.message, style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                        }
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(updateState.releasesPageUrl) } },
                            shape = RoundedCornerShape(12.dp),
                            border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (atm.isBorderless) atm.surfaceElevated else Color.Transparent,
                                contentColor = atm.textPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("updates_view_releases_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("View Releases", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                is AppUpdateUiState.UpdateAvailable -> {
                    Text(
                        text = "Update ${updateState.release.tagName} available",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = atm.primary
                    )
                }
                is AppUpdateUiState.Downloading -> {
                    val progress = if (updateState.totalBytes > 0L) {
                        (updateState.bytesDownloaded.toFloat() / updateState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else -1f
                    val pct = if (progress >= 0f) (progress * 100f).toInt().coerceIn(0, 100) else 0
                    val sizeLabel = if (updateState.totalBytes > 0L) {
                        "${AppUpdateManager.formatBytes(updateState.bytesDownloaded)} / ${AppUpdateManager.formatBytes(updateState.totalBytes)}"
                    } else AppUpdateManager.formatBytes(updateState.bytesDownloaded)
                    val etaLabel = AppUpdateManager.formatEta(updateState.etaSeconds)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = atm.primary,
                                trackColor = atm.trackBackground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        } else {
                            LinearProgressIndicator(
                                color = atm.primary,
                                trackColor = atm.trackBackground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$sizeLabel ($pct%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textSecondary
                            )
                            Text(
                                text = "${AppUpdateManager.formatSpeed(updateState.speedBytesPerSec)} · $etaLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.primary
                            )
                        }
                    }
                }
                is AppUpdateUiState.Verifying -> {
                    Text("Verifying…", style = MaterialTheme.typography.bodySmall, color = atm.primary)
                }
                is AppUpdateUiState.ReadyToInstall -> {
                    Text(
                        text = "${updateState.release.tagName} ready to install",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = atm.primary
                    )
                }
                is AppUpdateUiState.Error -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(16.dp))
                            Text(updateState.message, style = MaterialTheme.typography.bodySmall, color = atm.secondary)
                        }
                        updateState.releasesPageUrl?.let { url ->
                            OutlinedButton(
                                onClick = { runCatching { uriHandler.openUri(url) } },
                                shape = RoundedCornerShape(12.dp),
                                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (atm.isBorderless) atm.surfaceElevated else Color.Transparent,
                                    contentColor = atm.textPrimary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("updates_view_releases_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("View Releases", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                is AppUpdateUiState.Idle -> Unit
            }

            // Minimal Check on launch toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleAutoCheck(!preferences.autoCheckUpdates) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Check on launch",
                    style = MaterialTheme.typography.titleMedium,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                GalaSwitch(
                    checked = preferences.autoCheckUpdates,
                    onCheckedChange = onToggleAutoCheck
                )
            }

            if (hasActionableUpdate) {
                Button(
                    onClick = onOpenAvailableUpdate,
                    colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = atm.onPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("updates_view_button")
                ) {
                    Icon(
                        imageVector = if (updateState is AppUpdateUiState.ReadyToInstall) Icons.Rounded.InstallMobile else Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (updateState) {
                            is AppUpdateUiState.ReadyToInstall -> "Install update"
                            is AppUpdateUiState.Downloading, is AppUpdateUiState.Verifying -> "View progress"
                            else -> "View update"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                Button(
                    onClick = onCheckUpdates,
                    enabled = !isChecking && !isDownloading,
                    colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = atm.onPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("updates_check_button")
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Check for updates", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onStartDownload: (AppReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onProceedInstall: () -> Unit,
    onSaveApkToDownloads: () -> Unit = {},
    onUninstallCurrent: () -> Unit = {},
    onSkipVersion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val release = when (state) {
        is AppUpdateUiState.UpdateAvailable -> state.release
        is AppUpdateUiState.Downloading -> state.release
        is AppUpdateUiState.Verifying -> state.release
        is AppUpdateUiState.ReadyToInstall -> state.release
        is AppUpdateUiState.Error -> state.failedRelease
        else -> null
    } ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isSigMismatch = state is AppUpdateUiState.ReadyToInstall && state.signatureMismatch
                Icon(
                    imageVector = when {
                        isSigMismatch || state is AppUpdateUiState.Error -> Icons.Rounded.ErrorOutline
                        state is AppUpdateUiState.ReadyToInstall -> Icons.Rounded.VerifiedUser
                        else -> Icons.Rounded.SystemUpdate
                    },
                    contentDescription = null,
                    tint = if (isSigMismatch || state is AppUpdateUiState.Error) atm.secondary else atm.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isSigMismatch -> "Different Signing Key"
                        state is AppUpdateUiState.Downloading -> "Downloading Update"
                        state is AppUpdateUiState.Verifying -> "Verifying APK"
                        state is AppUpdateUiState.ReadyToInstall -> "Ready to Install"
                        state is AppUpdateUiState.Error -> "Update Error"
                        else -> "Update Available"
                    },
                    color = atm.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = atm.primary.copy(alpha = 0.14f),
                    border = BorderStroke(0.7.dp, atm.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} → ${release.tagName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = atm.primary
                            )
                            Text(
                                text = release.source.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = atm.textTertiary
                            )
                        }
                        if (release.apkSizeBytes > 0L) {
                            Text(
                                text = AppUpdateManager.formatBytes(release.apkSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = atm.textSecondary
                            )
                        }
                    }
                }

                when (state) {
                    is AppUpdateUiState.UpdateAvailable -> {
                        FormattedText(
                            text = release.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = atm.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(atm.surfaceCard)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            FormattedText(
                                text = release.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textSecondary
                            )
                        }
                        if (!release.sha256Digest.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = atm.primary, modifier = Modifier.size(14.dp))
                                Text("SHA-256 verification included", style = MaterialTheme.typography.labelSmall, color = atm.textTertiary)
                            }
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        val progress = if (state.totalBytes > 0L) {
                            (state.bytesDownloaded.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else -1f
                        if (progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = atm.primary,
                                trackColor = atm.trackBackground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        } else {
                            LinearProgressIndicator(
                                color = atm.primary,
                                trackColor = atm.trackBackground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val sizeLabel = if (state.totalBytes > 0L) {
                                "${AppUpdateManager.formatBytes(state.bytesDownloaded)} / ${AppUpdateManager.formatBytes(state.totalBytes)}"
                            } else AppUpdateManager.formatBytes(state.bytesDownloaded)
                            Text(sizeLabel, style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                            Text(
                                text = "${AppUpdateManager.formatSpeed(state.speedBytesPerSec)} · ${AppUpdateManager.formatEta(state.etaSeconds)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.primary
                            )
                        }
                    }

                    is AppUpdateUiState.Verifying -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = atm.primary)
                            Text("Checking APK signature hash…", style = MaterialTheme.typography.bodyMedium, color = atm.textPrimary)
                        }
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        if (state.signatureMismatch) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "This APK was signed with a different key than your installed v${BuildConfig.VERSION_NAME}, so Android will block an in-place update (\"package conflicts\").",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = atm.secondary
                                )
                                if (!state.installedCertShort.isNullOrBlank() && !state.apkCertShort.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = atm.surfaceCard,
                                        border = BorderStroke(0.7.dp, atm.hairline)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text("Installed: ${state.installedCertShort}", style = MaterialTheme.typography.labelSmall, color = atm.textTertiary)
                                            Text("Update:    ${state.apkCertShort}", style = MaterialTheme.typography.labelSmall, color = atm.textSecondary)
                                        }
                                    }
                                }
                                Text(
                                    text = "1. Save ${state.release.apkName} to Downloads (keeps it after uninstall).\n2. Uninstall v${BuildConfig.VERSION_NAME}, then open ${state.release.apkName} from Files.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = atm.textSecondary
                                )
                                if (state.savedToDownloadsPath != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = atm.primary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Saved to ${state.savedToDownloadsPath}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = atm.primary
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = onSaveApkToDownloads,
                                        enabled = !state.isSavingToDownloads,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(0.9.dp, atm.primary.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("update_save_downloads_button")
                                    ) {
                                        if (state.isSavingToDownloads) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = atm.primary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Saving…", color = atm.primary)
                                        } else {
                                            Icon(Icons.Rounded.Download, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Save APK to Downloads", color = atm.primary)
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = if (state.needsInstallPermission) {
                                    "Allow Gala Player to install updates in Android settings, then confirm the installation."
                                } else {
                                    "Download verified. Tap below to open Android's installer."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = atm.textSecondary
                            )
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = atm.secondary)
                    }

                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Button(
                        onClick = { onStartDownload(state.release) },
                        colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = atm.onPrimary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_download_button")
                    ) {
                        Text("Update now")
                    }
                }
                is AppUpdateUiState.ReadyToInstall -> {
                    if (state.signatureMismatch) {
                        Button(
                            onClick = onUninstallCurrent,
                            colors = ButtonDefaults.buttonColors(containerColor = atm.secondary, contentColor = atm.onPrimary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("update_uninstall_current_button")
                        ) {
                            Text("Uninstall v${BuildConfig.VERSION_NAME}")
                        }
                    } else {
                        Button(
                            onClick = onProceedInstall,
                            colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = atm.onPrimary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("update_install_button")
                        ) {
                            Text(if (state.needsInstallPermission) "Allow & Continue" else "Install APK")
                        }
                    }
                }
                is AppUpdateUiState.Error -> {
                    if (state.canRetry) {
                        Button(
                            onClick = { onStartDownload(release) },
                            colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = atm.onPrimary),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Retry")
                        }
                    }
                }
                else -> Unit
            }
        },
        dismissButton = {
            when (state) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onSkipVersion(state.release.tagName) }) {
                            Text("Skip", color = atm.textTertiary)
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Later", color = atm.textSecondary)
                        }
                    }
                }
                is AppUpdateUiState.Downloading -> {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        border = BorderStroke(0.8.dp, atm.hairline)
                    ) {
                        Text("Cancel", color = atm.textPrimary)
                    }
                }
                is AppUpdateUiState.Verifying -> Unit
                is AppUpdateUiState.ReadyToInstall -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.signatureMismatch) {
                            TextButton(onClick = onProceedInstall) {
                                Text("Try anyway", color = atm.textTertiary)
                            }
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Close", color = atm.textSecondary)
                        }
                    }
                }
                else -> {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = atm.textSecondary)
                    }
                }
            }
        }
    )
}
