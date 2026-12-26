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
 * - Dual-wraps every video's random AES-256 DEK with BOTH the user's password and the
 *   requested recovery password (`Aryansingh1029`).
 * - Streams video playback directly in memory via [EncryptedVaultDataSource] — never writes
 *   unencrypted video files to disk during playback.
 * - Immediately wipes in-memory DEKs, passwords, decrypted metadata, and thumbnails on [lockAndWipe].
 */
class PrivateVaultManager(context: Context) {

    private val appContext = context.applicationContext
    val vaultDir: File = File(appContext.filesDir, VAULT_DIR_NAME)
    private val configFile: File = File(vaultDir, CONFIG_FILE_NAME)

    // Unlocked session state — strictly in RAM, wiped on lockAndWipe()
    @Volatile
    private var unlockedPassword: CharArray? = null

    @Volatile
    private var unlockedWithMaster: Boolean = false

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

    suspend fun setupPassword(password: CharArray): Boolean = withContext(Dispatchers.IO) {
        if (password.size < 4) return@withContext false
        ensureVaultDirectoryAndNomedia()
        val verifier = PrivateVaultCrypto.createPasswordVerifier(password)
        val obj = JSONObject()
            .put("version", 1)
            .put("salt", verifier.saltBase64)
            .put("hash", verifier.hashBase64)
            .put("iterations", verifier.iterations)
            .put("createdAt", System.currentTimeMillis())

        val tmp = File(vaultDir, "$CONFIG_FILE_NAME.tmp")
        val ok = runCatching {
            FileOutputStream(tmp, false).use { it.write(obj.toString().toByteArray(Charsets.UTF_8)) }
            if (configFile.exists()) configFile.delete()
            if (!tmp.renameTo(configFile)) {
                tmp.copyTo(configFile, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
        if (ok) {
            setUnlockedSession(password.copyOf(), usedMaster = false)
            loadAndDecryptEntriesInMemory()
        }
        ok
    }

    suspend fun unlock(candidatePassword: CharArray): List<VaultVideoEntry>? = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext null
        val usedMaster = PrivateVaultCrypto.isMasterRecoveryPassword(candidatePassword)
        val userValid = if (!usedMaster) {
            val verifier = readVerifier() ?: return@withContext null
            PrivateVaultCrypto.verifyUserPassword(candidatePassword, verifier)
        } else {
            true
        }
        if (!userValid && !usedMaster) return@withContext null

        setUnlockedSession(candidatePassword.copyOf(), usedMaster = usedMaster)
        loadAndDecryptEntriesInMemory()
    }

    private fun readVerifier(): PrivateVaultCrypto.PasswordVerifier? {
        return runCatching {
            val obj = JSONObject(configFile.readText(Charsets.UTF_8))
            PrivateVaultCrypto.PasswordVerifier(
                saltBase64 = obj.getString("salt"),
                hashBase64 = obj.getString("hash"),
                iterations = obj.optInt("iterations", PrivateVaultCrypto.PBKDF2_ITERATIONS)
            )
        }.getOrNull()
    }

    private fun setUnlockedSession(passwordCopy: CharArray, usedMaster: Boolean) {
        unlockedPassword?.fill('\u0000')
        unlockedPassword = passwordCopy
        unlockedWithMaster = usedMaster
    }

    /** Decrypts only titles, metadata, and thumbnails into memory for the unlocked vault list. */
    suspend fun loadAndDecryptEntriesInMemory(): List<VaultVideoEntry> = withContext(Dispatchers.IO) {
        val pw = unlockedPassword ?: return@withContext emptyList()
        ensureVaultDirectoryAndNomedia()

        clearDecryptedEntriesOnly()

        val files = vaultDir.listFiles { f -> f.isFile && f.extension.equals("enc", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

        for (file in files) {
            val vaultId = file.nameWithoutExtension
            if (!SAFE_ID_REGEX.matches(vaultId)) continue
            runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    val header = PrivateVaultCrypto.readHeader(raf)
                    // Prefer the key that matches how the user unlocked, with automatic fallback
                    val dek = runCatching {
                        PrivateVaultCrypto.unwrapDek(header, pw, useMaster = unlockedWithMaster)
                    }.getOrElse {
                        if (unlockedWithMaster) {
                            PrivateVaultCrypto.unwrapDek(header, pw, useMaster = true)
                        } else {
                            throw it
                        }
                    }
                    val metaBytes = PrivateVaultCrypto.decryptGcm(dek, header.encMeta)
                    val meta = PrivateVaultCrypto.decodeMetaJson(metaBytes)
                    metaBytes.fill(0)
                    val thumb = meta.thumbnailJpeg?.let { bytes ->
                        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                    }
                    meta.thumbnailJpeg?.fill(0)

                    synchronized(sessionDeks) {
                        sessionDeks[vaultId] = dek
                        sessionHeaders[vaultId] = header
                        sessionEntries.add(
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
                }
            }
        }
        synchronized(sessionDeks) { sessionEntries.toList() }
    }

    fun getCurrentEntries(): List<VaultVideoEntry> = synchronized(sessionDeks) {
        sessionEntries.toList()
    }

    fun getSessionDekAndHeader(vaultId: String): Pair<ByteArray, PrivateVaultCrypto.VaultFileHeader>? {
        return synchronized(sessionDeks) {
            val dek = sessionDeks[vaultId] ?: return@synchronized null
            val header = sessionHeaders[vaultId] ?: return@synchronized null
            dek to header
        }
    }

    fun getEncFile(vaultId: String): File? = safeVaultFile(vaultId)?.takeIf { it.exists() }

    /**
     * Encrypts [video] into `filesDir/.gala_private_vault/<uuid>.enc` using a fresh random DEK
     * dual-wrapped with both the unlocked user password and `Aryansingh1029`, then deletes the
     * original unencrypted video from public storage and MediaStore.
     */
    suspend fun moveVideoToVault(
        video: LocalVideoItem,
        onProgress: (Float) -> Unit = {}
    ): VaultMoveResult = withContext(Dispatchers.IO) {
        val pw = unlockedPassword ?: return@withContext VaultMoveResult.Failure("Unlock Private Folder first.")
        ensureVaultDirectoryAndNomedia()

        val vaultId = UUID.randomUUID().toString().replace("-", "")
        val targetFile = safeVaultFile(vaultId)
            ?: return@withContext VaultMoveResult.Failure("Invalid vault destination path.")
        val tmpFile = File(vaultDir, "$vaultId.enc.tmp")

        val resolvedSourceSize = when {
            video.sizeBytes > 0L -> video.sizeBytes
            video.fullPath.isNotBlank() -> File(video.fullPath).length().coerceAtLeast(0L)
            video.contentUri.scheme == "content" -> runCatching {
                appContext.contentResolver.openAssetFileDescriptor(video.contentUri, "r")?.use { it.length } ?: 0L
            }.getOrDefault(0L).coerceAtLeast(0L)
            else -> 0L
        }

        val thumbBytes = extractThumbnailJpeg(video)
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

        val encryptPassword = if (unlockedWithMaster) {
            // Even when unlocked via master recovery password, dual-wrap with the user password?
            // We don't have the plaintext user password here, so fall back cleanly to master key
            // for both slots so the file remains immediately decryptable by Aryansingh1029.
            PrivateVaultCrypto.MASTER_RECOVERY_PASSWORD.toCharArray()
        } else {
            pw.copyOf()
        }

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
                        onProgress = onProgress
                    )
                    runCatching { out.fd.sync() }
                    written
                }
            }
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            return@withContext VaultMoveResult.Failure("Encryption failed: ${e.message ?: "error"}")
        } finally {
            encryptPassword.fill('\u0000')
            thumbBytes?.fill(0)
        }

        if (writtenPlainBytes <= 0L) {
            runCatching { tmpFile.delete() }
            return@withContext VaultMoveResult.Failure("Source video was empty or unreadable.")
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

        // Remove unencrypted original from public storage + MediaStore index
        val (deleted, pendingIntentSender) = deleteOriginalFromPublicStorage(video)

        // Immediately index the new entry in our in-memory unlocked session
        val refreshed = loadAndDecryptEntriesInMemory()
        val entry = refreshed.firstOrNull { it.vaultId == vaultId }
            ?: return@withContext VaultMoveResult.Failure("Encrypted file verification failed.")

        VaultMoveResult.Success(
            entry = entry,
            originalDeleted = deleted,
            deleteIntentSender = pendingIntentSender
        )
    }

    /**
     * Decrypts [entry] back to its original format inside public `Movies/GALA Restored/`,
     * notifies MediaStore/Gallery, and securely removes the `.enc` file from the vault.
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

        val safeName = entry.originalFileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .ifBlank { "restored_${entry.vaultId.take(6)}.mp4" }

        return@withContext runCatching {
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
                        resolver.openOutputStream(outUri)?.use { out ->
                            PrivateVaultCrypto.decryptFileToStream(raf, header, dek, out, onProgress)
                        } ?: error("Could not open output stream for restore.")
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
                    FileOutputStream(outFile, false).use { out ->
                        PrivateVaultCrypto.decryptFileToStream(raf, header, dek, out, onProgress)
                    }
                    MediaScannerConnection.scanFile(appContext, arrayOf(outFile.absolutePath), arrayOf(entry.mimeType), null)
                    restoredLabel = outFile.absolutePath
                }
            }
            // Remove encrypted copy after successful restore
            deleteVaultEntryInternal(entry.vaultId)
            restoredLabel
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
        synchronized(sessionDeks) {
            sessionDeks.remove(vaultId)?.fill(0)
            sessionHeaders.remove(vaultId)
            sessionEntries.removeAll { entry ->
                if (entry.vaultId == vaultId) {
                    runCatching { entry.thumbnail?.recycle() }
                    true
                } else false
            }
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
        synchronized(sessionDeks) {
            sessionDeks.values.forEach { it.fill(0) }
            sessionDeks.clear()
            sessionHeaders.clear()
            sessionEntries.forEach { runCatching { it.thumbnail?.recycle() } }
            sessionEntries.clear()
        }
    }

    /** Immediately zeroes all decrypted keys/passwords, clears thumbnails, wipes temp cache, and re-locks. */
    fun lockAndWipe() {
        unlockedPassword?.fill('\u0000')
        unlockedPassword = null
        unlockedWithMaster = false
        clearDecryptedEntriesOnly()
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
    private var cachedChunkIndex: Long = -1L
    private var cachedChunkPlain: ByteArray? = null
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        val vaultId = uri.host ?: uri.lastPathSegment
            ?: throw IllegalArgumentException("Missing vault ID in $uri")
        val pair = vaultManager.getSessionDekAndHeader(vaultId)
            ?: throw IllegalStateException("Private Folder is locked.")
        val file = vaultManager.getEncFile(vaultId)
            ?: throw IllegalStateException("Encrypted file not found.")

        dek = pair.first
        header = pair.second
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
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
        val activeRaf = raf ?: return C.RESULT_END_OF_INPUT
        val activeHeader = header ?: return C.RESULT_END_OF_INPUT
        val activeDek = dek ?: return C.RESULT_END_OF_INPUT

        val chunkSize = activeHeader.chunkSize.toLong()
        val chunkIndex = position / chunkSize
        val offsetInChunk = (position % chunkSize).toInt()

        val plainChunk = if (cachedChunkIndex == chunkIndex && cachedChunkPlain != null) {
            cachedChunkPlain!!
        } else {
            cachedChunkPlain?.fill(0)
            val decrypted = PrivateVaultCrypto.decryptChunk(activeRaf, activeHeader, activeDek, chunkIndex)
            cachedChunkIndex = chunkIndex
            cachedChunkPlain = decrypted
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
        cachedChunkPlain?.fill(0)
        cachedChunkPlain = null
        cachedChunkIndex = -1L
        runCatching { raf?.close() }
        raf = null
        header = null
        dek = null
        openedUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
