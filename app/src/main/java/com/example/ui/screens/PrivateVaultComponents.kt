package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.NoMediaLoopVideo
import com.example.video.VaultAutoLockMode
import com.example.video.VaultCooldownPolicy
import com.example.video.VaultVideoEntry
import com.example.video.VideoFormatUtils

private val VaultCyan = Color(0xFF00E5FF)
private val VaultCardBg = Color(0xFF131924)
private val VaultBorder = Color(0xFF263347)
private val VaultMuted = Color(0xFF94A3B8)

/**
 * Dark-themed GALA Private Folder authentication gate.
 * Handles BOTH first-time password/PIN creation & confirmation AND subsequent unlock logins.
 */
@Composable
fun PrivateVaultLockScreen(
    isSetupMode: Boolean,
    encryptedFileCount: Int,
    errorMessage: String?,
    isBusy: Boolean,
    onSetupConfirm: (password: String) -> Unit,
    onUnlockAttempt: (password: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    cooldownRemainingMs: Long = 0L
) {
    var password by remember(isSetupMode) { mutableStateOf("") }
    var confirmPassword by remember(isSetupMode) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember(isSetupMode, errorMessage) { mutableStateOf<String?>(null) }

    val isCoolingDown = !isSetupMode && cooldownRemainingMs > 0L
    val displayedError = localError ?: errorMessage

    fun submit() {
        if (isBusy || isCoolingDown) return
        if (isSetupMode) {
            when {
                password.length < 4 -> localError = "Enter at least 4 characters or digits."
                password != confirmPassword -> localError = "Passwords do not match."
                else -> {
                    localError = null
                    onSetupConfirm(password)
                }
            }
        } else {
            if (password.isBlank()) {
                localError = "Enter your Private Folder password."
            } else {
                localError = null
                onUnlockAttempt(password)
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = VaultCyan,
        unfocusedBorderColor = VaultBorder,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        cursorColor = VaultCyan,
        focusedContainerColor = Color(0xFF0B1018),
        unfocusedContainerColor = Color(0xFF0B1018)
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = VaultCardBg,
            border = BorderStroke(1.dp, VaultBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(if (isSetupMode) "vault_setup_card" else "vault_login_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(VaultCyan.copy(alpha = 0.22f), Color(0xFF3B82F6).copy(alpha = 0.18f))
                            )
                        )
                        .border(1.dp, VaultCyan.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSetupMode) Icons.Rounded.Shield else Icons.Rounded.Lock,
                        contentDescription = if (isSetupMode) "Set up vault" else "Vault locked",
                        tint = VaultCyan,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Text(
                    text = if (isSetupMode) "Create Private Folder Lock" else "Private Folder Locked",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isSetupMode) {
                        "Set a password or PIN to encrypt your private videos with AES-256."
                    } else if (encryptedFileCount > 0) {
                        "$encryptedFileCount encrypted ${if (encryptedFileCount == 1) "video" else "videos"} sealed inside GALA Vault."
                    } else {
                        "Enter your password or PIN to unlock and decrypt."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = VaultMuted,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(2.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localError = null
                    },
                    label = { Text(if (isSetupMode) "Create password / PIN" else "Password / PIN", color = VaultMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isSetupMode) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (!isSetupMode) submit() }),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = VaultMuted
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_password_input")
                )

                if (isSetupMode) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            localError = null
                        },
                        label = { Text("Confirm password / PIN", color = VaultMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_confirm_password_input")
                    )
                }

                if (isCoolingDown) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_cooldown_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Too many attempts · Retry in ${VaultCooldownPolicy.formatCooldownSeconds(cooldownRemainingMs)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFF59E0B),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (!displayedError.isNullOrBlank()) {
                    Text(
                        text = displayedError,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFF6B6B),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_error_text")
                    )
                }

                Button(
                    onClick = { submit() },
                    enabled = !isBusy && !isCoolingDown,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VaultCyan,
                        contentColor = Color(0xFF041016),
                        disabledContainerColor = VaultCyan.copy(alpha = 0.35f),
                        disabledContentColor = Color.White.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(if (isSetupMode) "vault_setup_submit" else "vault_unlock_submit")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = Color(0xFF041016),
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = when {
                                isSetupMode -> "Create & Unlock"
                                isCoolingDown -> "Locked (${VaultCooldownPolicy.formatCooldownSeconds(cooldownRemainingMs)})"
                                else -> "Unlock Vault"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("vault_cancel_button")
                ) {
                    Text("Cancel", color = VaultMuted)
                }
            }
        }
    }
}

/**
 * Unlocked encrypted Private Folder view. Displays only in-memory decrypted titles and
 * thumbnails, streams playback directly via `EncryptedVaultDataSource`, and lets users
 * restore (`Unlock & Move Out`) or permanently delete `.enc` entries.
 */
@Composable
fun PrivateVaultContent(
    entries: List<VaultVideoEntry>,
    contentPadding: PaddingValues,
    onPlayEntry: (VaultVideoEntry) -> Unit,
    onRestoreEntry: (VaultVideoEntry) -> Unit,
    onDeleteEntry: (VaultVideoEntry) -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier,
    autoLockMode: VaultAutoLockMode = VaultAutoLockMode.IMMEDIATE,
    onChangeAutoLockMode: (VaultAutoLockMode) -> Unit = {}
) {
    val context = LocalContext.current
    var showAutoLockMenu by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val win = context.findVaultActivity()?.window
        val hadSecure = win != null && (win.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (win != null && !hadSecure) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (win != null && !hadSecure) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Security banner showing active AES-256 protection, auto-lock timeout picker & quick Lock button
        Surface(
            color = Color(0xFF0E1D28),
            border = BorderStroke(0.8.dp, VaultCyan.copy(alpha = 0.28f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EnhancedEncryption,
                    contentDescription = "AES-256 encrypted",
                    tint = VaultCyan,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAutoLockMenu = true }
                            .padding(horizontal = 6.dp)
                            .testTag("vault_autolock_selector"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-lock: ${autoLockMode.label}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFE2E8F0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Change auto-lock timeout",
                            tint = VaultMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showAutoLockMenu,
                        onDismissRequest = { showAutoLockMenu = false },
                        containerColor = Color(0xFF151C28)
                    ) {
                        VaultAutoLockMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.label,
                                        color = if (mode == autoLockMode) VaultCyan else Color.White,
                                        fontWeight = if (mode == autoLockMode) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    if (mode == autoLockMode) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = VaultCyan)
                                    }
                                },
                                onClick = {
                                    onChangeAutoLockMode(mode)
                                    showAutoLockMenu = false
                                }
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onLockNow,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vault_lock_now_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = VaultCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Lock", color = VaultCyan, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = contentPadding.calculateBottomPadding() + 48.dp, start = 28.dp, end = 28.dp),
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
                    Text(
                        text = "Private Folder is empty",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                    Text(
                        text = "Open the menu on any video in All folders and tap \"Move to Private Folder\" to encrypt and hide it here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VaultMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("vault_entries_list"),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 6.dp,
                    bottom = contentPadding.calculateBottomPadding() + 92.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(entries, key = { it.vaultId }) { entry ->
                    VaultVideoRow(
                        entry = entry,
                        onPlay = { onPlayEntry(entry) },
                        onRestore = { onRestoreEntry(entry) },
                        onDelete = { onDeleteEntry(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultVideoRow(
    entry: VaultVideoEntry,
    onPlay: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = VaultCardBg,
        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("vault_video_${entry.vaultId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0F16)),
                contentAlignment = Alignment.Center
            ) {
                val thumbBmp = entry.thumbnail?.takeIf { !it.isRecycled }
                if (thumbBmp != null) {
                    Image(
                        bitmap = thumbBmp.asImageBitmap(),
                        contentDescription = entry.originalFileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                // Encrypted vault badge
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Encrypted",
                        tint = VaultCyan,
                        modifier = Modifier.size(11.dp)
                    )
                }
                if (entry.durationMs > 0L) {
                    Text(
                        text = VideoFormatUtils.formatDuration(entry.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = entry.originalFileName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildList {
                    if (entry.sizeBytes > 0L) add(VideoFormatUtils.formatSize(entry.sizeBytes))
                    if (entry.height > 0) add("${entry.height}p")
                    add("AES-256 .enc")
                }.joinToString(" · ")
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = VaultMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options for ${entry.originalFileName}",
                        tint = Color.White.copy(alpha = 0.78f)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = Color(0xFF1C2331)
                ) {
                    DropdownMenuItem(
                        text = { Text("Play securely", color = Color.White) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = VaultCyan) },
                        onClick = {
                            showMenu = false
                            onPlay()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Unlock & Move Out", color = Color.White) },
                        leadingIcon = { Icon(Icons.Rounded.LockOpen, null, tint = Color(0xFF34D399)) },
                        onClick = {
                            showMenu = false
                            onRestore()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete permanently", color = Color(0xFFFF6B6B)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Color(0xFFFF6B6B)) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun VaultOperationProgressDialog(
    title: String,
    subtitle: String,
    progress: Float
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = Color(0xFF151C28),
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, color = VaultMuted, style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = VaultCyan,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                Text(
                    text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                    color = VaultCyan,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        confirmButton = {}
    )
}

private tailrec fun Context.findVaultActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findVaultActivity()
    else -> null
}
