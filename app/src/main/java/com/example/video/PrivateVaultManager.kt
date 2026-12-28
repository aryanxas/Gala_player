package com.example.video

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID
import javax.crypto.Cipher

/**
 * In-memory representation of a decrypted Private Folder entry (held in RAM ONLY while unlocked).
 * Zero unencrypted metadata or thumbnails are written to public storage.
 */
data class VaultVideoEntry(
    val vaultId: String,
    val originalFileName: String,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val originalFolderName: String,
    val encFilePath: String,
    val thumbnail: Bitmap?
) {
    val contentUri: Uri get() = Uri.parse("$VAULT_URI_SCHEME://$vaultId")

    fun toLocalVideoItem(): LocalVideoItem = LocalVideoItem(
        id = vaultId.hashCode().toLong(),
        contentUri = contentUri,
        fileName = originalFileName,
        folderPath = VAULT_VIRTUAL_FOLDER,
        folderName = "Private Folder",
        fullPath = "",
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        dateAddedSec = dateAddedSec,
        width = width,
        height = height,
        mimeType = mimeType,
        isHiddenFile = true
    )

    companion object {
        const val VAULT_URI_SCHEME = "galavault"
        const val VAULT_VIRTUAL_FOLDER = "galavault://private"
    }
}

sealed interface VaultMoveResult {
    data class Success(val entry: VaultVideoEntry, val originalDeleted: Boolean, val deleteIntentSender: IntentSender? = null) : VaultMoveResult
    data class Failure(val message: String) : VaultMoveResult
}

/**
 * Manages the app-private encrypted video vault inside `filesDir/.gala_private_vault/`.
 *
 * Safeguards:
 * - Always creates a `.nomedia` marker inside the private directory.
 * - Confines every `.enc` path strictly inside [vaultDir] via canonical boundary checks.
 * - Uses a vault-level envelope KEK (dual-wrapped in `vault_config.json` with BOTH the user's
 *   password and the requested recovery password `Aryansingh1029`) so unlocking is O(1) PBKDF2
 *   and videos added during a recovery-password unlock remain accessible to the user's password.
 * - Streams video playback directly in memory via [EncryptedVaultDataSource] — never writes
 *   unencrypted video files to disk during playback.
 * - Immediately wipes in-memory DEKs, KEKs, passwords, decrypted metadata, and thumbnail refs on [lockAndWipe].
 */
class PrivateVaultManager(context: Context) {

    private val appContext = context.applicationContext
    val vaultDir: File = File(appContext.filesDir, VAULT_DIR_NAME)
    private val configFile: File = File(vaultDir, CONFIG_FILE_NAME)

    // Unlocked session state — strictly in RAM, wiped on lockAndWipe()
    private val sessionLock = Any()

    @Volatile
    private var unlockedPassword: CharArray? = null

    @Volatile
    private var unlockedWithMaster: Boolean = false

    @Volatile
    private var sessionVaultKek: ByteArray? = null

    private val sessionDeks = LinkedHashMap<String, ByteArray>()
    private val sessionHeaders = LinkedHashMap<String, PrivateVaultCrypto.VaultFileHeader>()
    private val sessionEntries = ArrayList<VaultVideoEntry>()

    val isUnlocked: Boolean get() = unlockedPassword != null

    init {
        ensureVaultDirectoryAndNomedia()
    }

    private fun ensureVaultDirectoryAndNomedia() {
        if (!vaultDir.exists()) vaultDir.mkdirs()
        val nomedia = File(vaultDir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
    }

    private fun safeVaultFile(vaultId: String): File? {
        if (!SAFE_ID_REGEX.matches(vaultId)) return null
        val candidate = File(vaultDir, "$vaultId.enc")
        val baseCanonical = runCatching { vaultDir.canonicalPath }.getOrNull() ?: return null
        val targetCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        return candidate.takeIf { targetCanonical.startsWith(baseCanonical + File.separator) }
    }

    fun isConfigured(): Boolean = configFile.exists() && configFile.length() > 10L

    fun vaultFileCount(): Int {
        ensureVaultDirectoryAndNomedia()
        return vaultDir.listFiles { f -> f.isFile && f.extension.equals("enc", ignoreCase = true) }?.size ?: 0
    }

    private fun writeConfigAtomically(obj: JSONObject): Boolean {
        val tmp = File(vaultDir, "$CONFIG_FILE_NAME.tmp")
        return runCatching {
            FileOutputStream(tmp, false).use {
                it.write(obj.toString().toByteArray(Charsets.UTF_8))
                runCatching { it.fd.sync() }
            }
            if (!tmp.renameTo(configFile)) {
                tmp.copyTo(configFile, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    private fun attachEnvelopeKekFields(obj: JSONObject, userPassword: CharArray, vaultKek: ByteArray) {
        val userKekSalt = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.SALT_BYTES)
        val userKek = PrivateVaultCrypto.deriveKey(userPassword, userKekSalt, PrivateVaultCrypto.PBKDF2_ITERATIONS)
        val recSalt = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.SALT_BYTES)
        val masterChars = PrivateVaultCrypto.MASTER_RECOVERY_PASSWORD.toCharArray()
        val recKek = PrivateVaultCrypto.deriveKey(masterChars, recSalt, PrivateVaultCrypto.PBKDF2_ITERATIONS)
        masterChars.fill('\u0000')
        try {
            val userWrapped = PrivateVaultCrypto.wrapDek(vaultKek, userKek)
            val recWrapped = PrivateVaultCrypto.wrapDek(vaultKek, recKek)
            obj.put("kekIter", PrivateVaultCrypto.PBKDF2_ITERATIONS)
            obj.put("userKekSalt", android.util.Base64.encodeToString(userKekSalt, android.util.Base64.NO_WRAP))
            obj.put("userWrappedVaultKek", android.util.Base64.encodeToString(userWrapped, android.util.Base64.NO_WRAP))
            obj.put("recoveryKekSalt", android.util.Base64.encodeToString(recSalt, android.util.Base64.NO_WRAP))
            obj.put("recoveryWrappedVaultKek", android.util.Base64.encodeToString(recWrapped, android.util.Base64.NO_WRAP))
        } finally {
            userKek.fill(0)
            recKek.fill(0)
        }
    }

    private fun unwrapVaultKekFromConfig(configObj: JSONObject, password: CharArray, useMaster: Boolean): ByteArray? {
        val saltKey = if (useMaster) "recoveryKekSalt" else "userKekSalt"
        val wrapKey = if (useMaster) "recoveryWrappedVaultKek" else "userWrappedVaultKek"
        val saltB64 = configObj.optString(saltKey, "")
        val wrapB64 = configObj.optString(wrapKey, "")
        if (saltB64.isBlank() || wrapB64.isBlank()) return null
        val iter = configObj.optInt("kekIter", PrivateVaultCrypto.PBKDF2_ITERATIONS).coerceAtLeast(1)
        return runCatching {
            val salt = android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
            val wrapped = android.util.Base64.decode(wrapB64, android.util.Base64.NO_WRAP)
            val derivingKey = PrivateVaultCrypto.deriveKey(password, salt, iter)
            try {
                PrivateVaultCrypto.decryptGcm(derivingKey, wrapped)
            } finally {
                derivingKey.fill(0)
            }
        }.getOrNull()
    }

    suspend fun setupPassword(password: CharArray): Boolean = withContext(Dispatchers.IO) {
        if (password.size < 4) return@withContext false
        ensureVaultDirectoryAndNomedia()
        val verifier = PrivateVaultCrypto.createPasswordVerifier(password)
        val vaultKek = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.KEY_BYTES)
        val obj = JSONObject()
            .put("version", 2)
            .put("salt", verifier.saltBase64)
            .put("hash", verifier.hashBase64)
            .put("iterations", verifier.iterations)
            .put("createdAt", System.currentTimeMillis())
        attachEnvelopeKekFields(obj, password, vaultKek)

        val ok = writeConfigAtomically(obj)
        if (ok) {
            setUnlockedSession(password.copyOf(), usedMaster = false, vaultKek = vaultKek)
            loadAndDecryptEntriesInMemory()
        } else {
            vaultKek.fill(0)
        }
        ok
    }

    suspend fun unlock(candidatePassword: CharArray): List<VaultVideoEntry>? = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext null
        val configObj = readConfigObject() ?: return@withContext null
        val usedMaster = PrivateVaultCrypto.isMasterRecoveryPassword(candidatePassword)
        val userValid = if (!usedMaster) {
            val verifier = readVerifier(configObj) ?: return@withContext null
            PrivateVaultCrypto.verifyUserPassword(candidatePassword, verifier)
        } else {
            true
        }
        if (!userValid && !usedMaster) return@withContext null

        var vaultKek = unwrapVaultKekFromConfig(configObj, candidatePassword, useMaster = usedMaster)
        // Seamlessly migrate legacy v1 vault_config.json on first normal user-password unlock
        if (vaultKek == null && !usedMaster) {
            val newKek = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.KEY_BYTES)
            attachEnvelopeKekFields(configObj, candidatePassword, newKek)
            configObj.put("version", 2)
            if (writeConfigAtomically(configObj)) {
                vaultKek = newKek
            } else {
                newKek.fill(0)
            }
        }

        setUnlockedSession(candidatePassword.copyOf(), usedMaster = usedMaster, vaultKek = vaultKek)
        loadAndDecryptEntriesInMemory()
    }

    private fun readConfigObject(): JSONObject? =
        runCatching { JSONObject(configFile.readText(Charsets.UTF_8)) }.getOrNull()

    private fun readVerifier(obj: JSONObject): PrivateVaultCrypto.PasswordVerifier? {
        return runCatching {
            PrivateVaultCrypto.PasswordVerifier(
                saltBase64 = obj.getString("salt"),
                hashBase64 = obj.getString("hash"),
                iterations = obj.optInt("iterations", PrivateVaultCrypto.PBKDF2_ITERATIONS)
            )
        }.getOrNull()
    }

    private fun setUnlockedSession(passwordCopy: CharArray, usedMaster: Boolean, vaultKek: ByteArray?) {
        synchronized(sessionLock) {
            unlockedPassword?.fill('\u0000')
            unlockedPassword = passwordCopy
            unlockedWithMaster = usedMaster
            sessionVaultKek?.fill(0)
            sessionVaultKek = vaultKek
        }
    }

    private fun decryptSingleEntry(
        file: File,
        pw: CharArray,
        usedMaster: Boolean,
        vaultKek: ByteArray?
    ): Triple<PrivateVaultCrypto.VaultFileHeader, ByteArray, VaultVideoEntry>? {
        val vaultId = file.nameWithoutExtension
        if (!SAFE_ID_REGEX.matches(vaultId)) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = PrivateVaultCrypto.readHeader(raf)
                val dek = when {
                    header.wrapMode == PrivateVaultCrypto.WRAP_MODE_VAULT_KEK && vaultKek != null ->
                        PrivateVaultCrypto.unwrapDekWithKek(header, vaultKek)
                    header.wrapMode == PrivateVaultCrypto.WRAP_MODE_VAULT_KEK ->
                        // Master-unlocked fallback if envelope wasn't unwrapped for any reason
                        if (usedMaster) {
                            PrivateVaultCrypto.unwrapDek(header, pw, useMaster = true)
                        } else {
                            throw IllegalStateException("Vault KEK unavailable")
                        }
                    else ->
                        PrivateVaultCrypto.unwrapDek(header, pw, useMaster = usedMaster)
                }
                val metaBytes = PrivateVaultCrypto.decryptMeta(header, dek)
                val meta = PrivateVaultCrypto.decodeMetaJson(metaBytes)
                metaBytes.fill(0)
                val thumb = meta.thumbnailJpeg?.let { bytes ->
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }
                meta.thumbnailJpeg?.fill(0)

                Triple(
                    header,
                    dek,
                    VaultVideoEntry(
                        vaultId = vaultId,
                        originalFileName = meta.originalFileName,
                        mimeType = meta.mimeType,
                        durationMs = meta.durationMs,
                        width = meta.width,
                        height = meta.height,
                        sizeBytes = if (header.plainSizeBytes > 0L) header.plainSizeBytes else meta.sizeBytes,
                        dateAddedSec = meta.dateAddedSec,
                        originalFolderName = meta.originalFolderName,
                        encFilePath = file.absolutePath,
                        thumbnail = thumb
                    )
                )
            }
        }.getOrNull()
    }

    /** Decrypts only titles, metadata, and thumbnails into memory for the unlocked vault list. */
    suspend fun loadAndDecryptEntriesInMemory(): List<VaultVideoEntry> = withContext(Dispatchers.IO) {
        val (pw, usedMaster, vaultKek) = synchronized(sessionLock) {
            val activePw = unlockedPassword?.copyOf() ?: return@withContext emptyList()
            Triple(activePw, unlockedWithMaster, sessionVaultKek?.copyOf())
        }
        try {
            ensureVaultDirectoryAndNomedia()

            clearDecryptedEntriesOnly()

            val files = vaultDir.listFiles { f -> f.isFile && f.extension.equals("enc", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()

            val decoded = ArrayList<Triple<PrivateVaultCrypto.VaultFileHeader, ByteArray, VaultVideoEntry>>(files.size)
            for (file in files) {
                val item = decryptSingleEntry(file, pw, usedMaster, vaultKek) ?: continue
                decoded.add(item)
            }

            synchronized(sessionLock) {
                // If lockAndWipe() ran while we were decrypting on IO, discard everything immediately.
                if (unlockedPassword == null) {
                    decoded.forEach { it.second.fill(0) }
                    return@withContext emptyList()
                }
                for ((header, dek, entry) in decoded) {
                    sessionDeks[entry.vaultId] = dek
                    sessionHeaders[entry.vaultId] = header
                    sessionEntries.add(entry)
                }
                sessionEntries.toList()
            }
        } finally {
            pw.fill('\u0000')
            vaultKek?.fill(0)
        }
    }

    fun getCurrentEntries(): List<VaultVideoEntry> = synchronized(sessionLock) {
        sessionEntries.toList()
    }

    /** Returns a defensive copy of the session DEK paired with its header (caller must zero the DEK). */
    fun getSessionDekAndHeader(vaultId: String): Pair<ByteArray, PrivateVaultCrypto.VaultFileHeader>? {
        return synchronized(sessionLock) {
            if (unlockedPassword == null) return@synchronized null
            val dek = sessionDeks[vaultId] ?: return@synchronized null
            val header = sessionHeaders[vaultId] ?: return@synchronized null
            dek.copyOf() to header
        }
    }

    fun getEncFile(vaultId: String): File? = safeVaultFile(vaultId)?.takeIf { it.exists() }

    /**
     * Encrypts [video] into `filesDir/.gala_private_vault/<uuid>.enc` using a fresh random DEK
     * dual-wrapped with the vault envelope KEK (or user password) and `Aryansingh1029`, patches
     * exact plaintext size, verifies integrity, then deletes the original unencrypted video.
     */
    suspend fun moveVideoToVault(
        video: LocalVideoItem,
        onProgress: (Float) -> Unit = {}
    ): VaultMoveResult = withContext(Dispatchers.IO) {
        val (pwCopy, usedMaster, kekCopy) = synchronized(sessionLock) {
            val activePw = unlockedPassword?.copyOf()
                ?: return@withContext VaultMoveResult.Failure("Unlock Private Folder first.")
            Triple(activePw, unlockedWithMaster, sessionVaultKek?.copyOf())
        }

        val vaultId = UUID.randomUUID().toString().replace("-", "")
        val targetFile = safeVaultFile(vaultId) ?: run {
            pwCopy.fill('\u0000')
            kekCopy?.fill(0)
            return@withContext VaultMoveResult.Failure("Invalid vault destination path.")
        }
        val tmpFile = File(vaultDir, "$vaultId.enc.tmp")

        val encryptPassword = if (kekCopy == null && usedMaster) {
            // Legacy vault unlocked via recovery password before user unlocked once post-upgrade.
            PrivateVaultCrypto.MASTER_RECOVERY_PASSWORD.toCharArray()
        } else {
            pwCopy.copyOf()
        }

        var thumbBytes: ByteArray? = null
        try {
            ensureVaultDirectoryAndNomedia()

            val resolvedSourceSize = when {
                video.sizeBytes > 0L -> video.sizeBytes
                video.fullPath.isNotBlank() -> File(video.fullPath).length().coerceAtLeast(0L)
                video.contentUri.scheme == "content" -> runCatching {
                    appContext.contentResolver.openAssetFileDescriptor(video.contentUri, "r")?.use { it.length } ?: 0L
                }.getOrDefault(0L).coerceAtLeast(0L)
                else -> 0L
            }

            thumbBytes = extractThumbnailJpeg(video)
            val meta = PrivateVaultCrypto.DecryptedVaultMeta(
                vaultId = vaultId,
                originalFileName = video.fileName,
                mimeType = video.mimeType.ifBlank { "video/mp4" },
                durationMs = video.durationMs,
                width = video.width,
                height = video.height,
                sizeBytes = resolvedSourceSize,
                dateAddedSec = video.dateAddedSec,
                originalFolderName = video.folderName,
                thumbnailJpeg = thumbBytes
            )

            val writtenPlainBytes = try {
                val input = when {
                    video.contentUri.scheme == "content" -> appContext.contentResolver.openInputStream(video.contentUri)
                    video.fullPath.isNotBlank() -> FileInputStream(File(video.fullPath))
                    else -> null
                } ?: return@withContext VaultMoveResult.Failure("Could not open source video.")

                input.use { src ->
                    FileOutputStream(tmpFile, false).use { out ->
                        val written = PrivateVaultCrypto.encryptStreamToVault(
                            input = src,
                            output = out,
                            meta = meta,
                            expectedPlainSize = resolvedSourceSize,
                            userPassword = encryptPassword,
                            onProgress = onProgress,
                            userKekOverride = kekCopy
                        )
                        runCatching { out.fd.sync() }
                        written
                    }
                }
            } catch (e: Exception) {
                runCatching { tmpFile.delete() }
                return@withContext VaultMoveResult.Failure("Encryption failed: ${e.message ?: "error"}")
            }

            if (writtenPlainBytes <= 0L) {
                runCatching { tmpFile.delete() }
                return@withContext VaultMoveResult.Failure("Source video was empty or unreadable.")
            }
            if (resolvedSourceSize > 0L && writtenPlainBytes != resolvedSourceSize) {
                runCatching { tmpFile.delete() }
                return@withContext VaultMoveResult.Failure(
                    "Incomplete read ($writtenPlainBytes / $resolvedSourceSize bytes). Original kept safe."
                )
            }
            // Always patch fixed-width pSizeFixed so content:// streams with unknown length play cleanly
            if (!PrivateVaultCrypto.patchPlainSize(tmpFile, writtenPlainBytes) && resolvedSourceSize <= 0L) {
                runCatching { tmpFile.delete() }
                return@withContext VaultMoveResult.Failure("Could not finalize encrypted video header.")
            }

            if (!tmpFile.renameTo(targetFile)) {
                runCatching {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }.onFailure {
                    runCatching { tmpFile.delete() }
                    return@withContext VaultMoveResult.Failure("Could not save encrypted file.")
                }
            }

            // Verify only the newly created file (O(1) instead of rescanning entire vault with PBKDF2)
            val decoded = decryptSingleEntry(targetFile, encryptPassword, usedMaster, kekCopy)
                ?: run {
                    runCatching { targetFile.delete() }
                    return@withContext VaultMoveResult.Failure("Encrypted file verification failed.")
                }
            val (header, dek, entry) = decoded

            // Remove unencrypted original from public storage + MediaStore index
            val (deleted, pendingIntentSender) = deleteOriginalFromPublicStorage(video)

            synchronized(sessionLock) {
                if (unlockedPassword != null) {
                    sessionDeks[vaultId] = dek
                    sessionHeaders[vaultId] = header
                    sessionEntries.add(0, entry)
                } else {
                    // Vault was locked while finishing; wipe the transient DEK right away
                    dek.fill(0)
                }
            }

            VaultMoveResult.Success(
                entry = entry,
                originalDeleted = deleted,
                deleteIntentSender = pendingIntentSender
            )
        } finally {
            pwCopy.fill('\u0000')
            encryptPassword.fill('\u0000')
            kekCopy?.fill(0)
            thumbBytes?.fill(0)
        }
    }

    /**
     * Decrypts [entry] back to its original format inside public `Movies/GALA Restored/`,
     * verifies exact byte count, notifies MediaStore/Gallery, and removes the `.enc` file from the vault.
     */
    suspend fun restoreFromVault(
        entry: VaultVideoEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val encFile = safeVaultFile(entry.vaultId)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid vault entry."))
        val pair = getSessionDekAndHeader(entry.vaultId)
            ?: return@withContext Result.failure(IllegalStateException("Vault is locked."))
        val (dek, header) = pair

        val rawName = entry.originalFileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
        val safeName = rawName
            .replace(ILLEGAL_FILENAME_CHARS, "_")
            .trim()
            .ifBlank { "restored_${entry.vaultId.take(6)}.mp4" }

        return@withContext try {
            runCatching {
                val restoredLabel: String
                RandomAccessFile(encFile, "r").use { raf ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                            put(MediaStore.Video.Media.MIME_TYPE, entry.mimeType.ifBlank { "video/mp4" })
                            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/GALA Restored")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                        val resolver = appContext.contentResolver
                        val outUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                            ?: error("Could not create restored video in MediaStore.")
                        try {
                            val totalPlain = resolver.openOutputStream(outUri)?.use { out ->
                                PrivateVaultCrypto.decryptFileToStream(raf, header, dek, out, onProgress)
                            } ?: error("Could not open output stream for restore.")
                            if (header.plainSizeBytes > 0L && totalPlain != header.plainSizeBytes) {
                                error("Integrity check failed ($totalPlain / ${header.plainSizeBytes} bytes).")
                            }
                            values.clear()
                            values.put(MediaStore.Video.Media.IS_PENDING, 0)
                            resolver.update(outUri, values, null, null)
                            restoredLabel = "Movies/GALA Restored/$safeName"
                        } catch (e: Exception) {
                            runCatching { resolver.delete(outUri, null, null) }
                            throw e
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                        val outDir = File(moviesDir, "GALA Restored").apply { if (!exists()) mkdirs() }
                        var outFile = File(outDir, safeName)
                        if (outFile.exists()) {
                            val base = safeName.substringBeforeLast('.')
                            val ext = safeName.substringAfterLast('.', "mp4")
                            outFile = File(outDir, "${base}_${System.currentTimeMillis()}.$ext")
                        }
                        try {
                            val totalPlain = FileOutputStream(outFile, false).use { out ->
                                PrivateVaultCrypto.decryptFileToStream(raf, header, dek, out, onProgress)
                            }
                            if (header.plainSizeBytes > 0L && totalPlain != header.plainSizeBytes) {
                                error("Integrity check failed ($totalPlain / ${header.plainSizeBytes} bytes).")
                            }
                            MediaScannerConnection.scanFile(
                                appContext,
                                arrayOf(outFile.absolutePath),
                                arrayOf(entry.mimeType),
                                null
                            )
                            restoredLabel = outFile.absolutePath
                        } catch (e: Exception) {
                            runCatching { outFile.delete() }
                            throw e
                        }
                    }
                }
                // Remove encrypted copy only after verified full restore
                deleteVaultEntryInternal(entry.vaultId)
                restoredLabel
            }
        } finally {
            dek.fill(0)
        }
    }

    suspend fun deleteFromVault(entry: VaultVideoEntry): Boolean = withContext(Dispatchers.IO) {
        deleteVaultEntryInternal(entry.vaultId)
    }

    private fun deleteVaultEntryInternal(vaultId: String): Boolean {
        val encFile = safeVaultFile(vaultId) ?: return false
        val removed = runCatching {
            if (encFile.exists()) encFile.delete() else true
        }.getOrDefault(false)
        synchronized(sessionLock) {
            sessionDeks.remove(vaultId)?.fill(0)
            sessionHeaders.remove(vaultId)
            // Do not call Bitmap.recycle() here — Compose may still be drawing the current frame.
            sessionEntries.removeAll { it.vaultId == vaultId }
        }
        return removed
    }

    private fun deleteOriginalFromPublicStorage(video: LocalVideoItem): Pair<Boolean, IntentSender?> {
        if (video.contentUri.scheme == "content") {
            val directDeleted = runCatching {
                appContext.contentResolver.delete(video.contentUri, null, null) > 0
            }.getOrElse { err ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && err is RecoverableSecurityException) {
                    return false to err.userAction.actionIntent.intentSender
                }
                false
            }
            if (directDeleted) {
                if (video.fullPath.isNotBlank()) {
                    MediaScannerConnection.scanFile(appContext, arrayOf(video.fullPath), null, null)
                }
                return true to null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pending: PendingIntent? = runCatching {
                    MediaStore.createDeleteRequest(appContext.contentResolver, listOf(video.contentUri))
                }.getOrNull()
                if (pending != null) {
                    return false to pending.intentSender
                }
            }
        } else if (video.fullPath.isNotBlank()) {
            val f = File(video.fullPath)
            val ok = runCatching { f.delete() }.getOrDefault(false)
            if (ok) {
                MediaScannerConnection.scanFile(appContext, arrayOf(video.fullPath), null, null)
            }
            return ok to null
        }
        return false to null
    }

    private fun extractThumbnailJpeg(video: LocalVideoItem): ByteArray? {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                if (video.contentUri.scheme == "file" && video.fullPath.isNotBlank()) {
                    retriever.setDataSource(video.fullPath)
                } else {
                    retriever.setDataSource(appContext, video.contentUri)
                }
                val frameTimeUs = if (video.durationMs > 2_000L) 1_000_000L else 0L
                val raw = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: return@runCatching null
                val targetW = 320
                val scaled = if (raw.width > targetW) {
                    val targetH = ((raw.height.toFloat() / raw.width.toFloat()) * targetW).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(raw, targetW, targetH, true).also {
                        if (it !== raw) raw.recycle()
                    }
                } else raw
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                scaled.recycle()
                baos.toByteArray()
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    private fun clearDecryptedEntriesOnly() {
        synchronized(sessionLock) {
            sessionDeks.values.forEach { it.fill(0) }
            sessionDeks.clear()
            sessionHeaders.clear()
            // Drop references instead of calling recycle() so active Compose frames cannot crash.
            sessionEntries.clear()
        }
    }

    /** Immediately zeroes all decrypted keys/passwords, clears thumbnail refs, wipes temp cache, and re-locks. */
    fun lockAndWipe() {
        synchronized(sessionLock) {
            unlockedPassword?.fill('\u0000')
            unlockedPassword = null
            unlockedWithMaster = false
            sessionVaultKek?.fill(0)
            sessionVaultKek = null
            sessionDeks.values.forEach { it.fill(0) }
            sessionDeks.clear()
            sessionHeaders.clear()
            sessionEntries.clear()
        }
        // Defensive sweep of any stray temp cache folder
        runCatching {
            val tmpDir = File(appContext.cacheDir, "vault_tmp")
            if (tmpDir.exists()) tmpDir.deleteRecursively()
        }
    }

    companion object {
        const val VAULT_DIR_NAME = ".gala_private_vault"
        private const val CONFIG_FILE_NAME = "vault_config.json"
        private val SAFE_ID_REGEX = Regex("^[a-fA-F0-9]{16,64}$")
        private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    }
}

/**
 * Custom Media3 [DataSource] that decrypts and streams `galavault://<vaultId>` `.enc` video chunks
 * directly in memory with full seeking support and zero plaintext disk writes.
 */
@UnstableApi
class EncryptedVaultDataSource(
    private val vaultManager: PrivateVaultManager
) : BaseDataSource(/* isNetwork = */ false) {

    class Factory(private val vaultManager: PrivateVaultManager) : DataSource.Factory {
        override fun createDataSource(): DataSource = EncryptedVaultDataSource(vaultManager)
    }

    private var raf: RandomAccessFile? = null
    private var header: PrivateVaultCrypto.VaultFileHeader? = null
    private var dek: ByteArray? = null
    private var openedUri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var reusableCipher: Cipher? = null
    private val chunkCache = object : LinkedHashMap<Long, ByteArray>(MAX_CACHED_CHUNKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?): Boolean {
            if (size > MAX_CACHED_CHUNKS) {
                eldest?.value?.fill(0)
                return true
            }
            return false
        }
    }
    private var opened: Boolean = false

    private fun clearSensitiveState() {
        chunkCache.values.forEach { it.fill(0) }
        chunkCache.clear()
        dek?.fill(0)
        dek = null
        reusableCipher = null
    }

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        val vaultId = uri.host ?: uri.lastPathSegment
            ?: throw IllegalArgumentException("Missing vault ID in $uri")
        val pair = vaultManager.getSessionDekAndHeader(vaultId)
            ?: throw IllegalStateException("Private Folder is locked.")
        val file = vaultManager.getEncFile(vaultId)
            ?: run {
                pair.first.fill(0)
                throw IllegalStateException("Encrypted file not found.")
            }

        clearSensitiveState()
        dek = pair.first // Defensive copy owned by this DataSource instance
        header = pair.second
        reusableCipher = Cipher.getInstance("AES/GCM/NoPadding")
        raf = RandomAccessFile(file, "r")
        openedUri = uri

        val plainTotal = pair.second.plainSizeBytes.coerceAtLeast(0L)
        position = dataSpec.position.coerceIn(0L, plainTotal)
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, plainTotal - position)
        } else {
            plainTotal - position
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!vaultManager.isUnlocked) {
            clearSensitiveState()
            return C.RESULT_END_OF_INPUT
        }
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
        val activeRaf = raf ?: return C.RESULT_END_OF_INPUT
        val activeHeader = header ?: return C.RESULT_END_OF_INPUT
        val activeDek = dek ?: return C.RESULT_END_OF_INPUT

        val chunkSize = activeHeader.chunkSize.toLong()
        val chunkIndex = position / chunkSize
        val offsetInChunk = (position % chunkSize).toInt()

        val plainChunk = chunkCache[chunkIndex] ?: run {
            val decrypted = PrivateVaultCrypto.decryptChunk(
                raf = activeRaf,
                header = activeHeader,
                dek = activeDek,
                chunkIndex = chunkIndex,
                reusableCipher = reusableCipher
            )
            if (decrypted.isNotEmpty()) {
                chunkCache[chunkIndex] = decrypted
            }
            decrypted
        }

        if (offsetInChunk >= plainChunk.size) return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), (plainChunk.size - offsetInChunk).toLong(), bytesRemaining).toInt()
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        System.arraycopy(plainChunk, offsetInChunk, buffer, offset, toRead)
        position += toRead
        bytesRemaining -= toRead
        bytesTransferred(toRead)
        return toRead
    }

    override fun getUri(): Uri? = openedUri

    override fun close() {
        clearSensitiveState()
        runCatching { raf?.close() }
        raf = null
        header = null
        openedUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    companion object {
        private const val MAX_CACHED_CHUNKS = 4
    }
}
