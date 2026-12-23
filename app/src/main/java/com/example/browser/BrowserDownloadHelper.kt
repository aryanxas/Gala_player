package com.example.browser

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.example.data.local.BrowserDao
import com.example.data.local.BrowserDownloadEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed class DownloadEnqueueResult {
    data class Started(val record: BrowserDownloadEntity) : DownloadEnqueueResult()
    data class Failed(val reason: String) : DownloadEnqueueResult()
}

class BrowserDownloadHelper(
    private val context: Context,
    private val browserDao: BrowserDao
) {
    private val downloadManager: DownloadManager? =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    suspend fun enqueueDownload(
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        suggestedName: String? = null
    ): DownloadEnqueueResult = withContext(Dispatchers.IO) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) {
            return@withContext DownloadEnqueueResult.Failed("Only secure http/https links can be downloaded.")
        }
        val dm = downloadManager
            ?: return@withContext DownloadEnqueueResult.Failed("System Download Manager is unavailable.")

        val safeFileName = BrowserSecurityHelper.sanitizeFileName(
            rawName = suggestedName,
            url = url,
            contentDisposition = contentDisposition,
            mimeType = mimeType
        )
        val relativePath = "${BrowserSecurityHelper.DOWNLOAD_SUBFOLDER}/$safeFileName"

        // Ensure subfolder exists on Android 7–9 before enqueueing
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    BrowserSecurityHelper.DOWNLOAD_SUBFOLDER
                )
                if (!dir.exists()) dir.mkdirs()
            }
        }

        val dmId = runCatching {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(safeFileName)
                setDescription("Saving to Downloads/${BrowserSecurityHelper.DOWNLOAD_SUBFOLDER}")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                if (!mimeType.isNullOrBlank()) {
                    setMimeType(mimeType.substringBefore(';').trim())
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, relativePath)
            }
            dm.enqueue(request)
        }.getOrElse { err ->
            return@withContext DownloadEnqueueResult.Failed(
                err.localizedMessage?.takeIf { it.isNotBlank() } ?: "Could not start download."
            )
        }

        val record = BrowserDownloadEntity(
            downloadManagerId = dmId,
            fileName = safeFileName,
            url = url,
            mimeType = mimeType?.substringBefore(';')?.trim().orEmpty(),
            subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER,
            status = "PENDING",
            bytesDownloaded = 0L,
            totalBytes = -1L,
            localUri = "",
            createdAtMs = System.currentTimeMillis()
        )
        val rowId = browserDao.insertDownload(record)
        DownloadEnqueueResult.Started(record.copy(id = rowId))
    }

    /**
     * Refreshes status for every PENDING/RUNNING download in Room against Android's DownloadManager.
     * Returns newly completed downloads so callers can notify/scan audio files.
     */
    suspend fun syncActiveDownloads(): List<BrowserDownloadEntity> = withContext(Dispatchers.IO) {
        val dm = downloadManager ?: return@withContext emptyList()
        val active = browserDao.getActiveDownloadsOnce()
        if (active.isEmpty()) return@withContext emptyList()

        val newlyCompleted = mutableListOf<BrowserDownloadEntity>()
        active.forEach { entity ->
            if (entity.downloadManagerId <= 0L) return@forEach
            val updated = querySingleManagerEntry(dm, entity) ?: return@forEach
            if (updated.status != entity.status ||
                updated.bytesDownloaded != entity.bytesDownloaded ||
                updated.totalBytes != entity.totalBytes ||
                updated.localUri != entity.localUri
            ) {
                browserDao.updateDownloadStatus(
                    id = entity.id,
                    status = updated.status,
                    bytes = updated.bytesDownloaded,
                    total = updated.totalBytes,
                    localUri = updated.localUri
                )
            }
            if (updated.status == "COMPLETED" && entity.status != "COMPLETED") {
                newlyCompleted.add(updated)
            }
        }
        newlyCompleted
    }

    suspend fun handleSystemDownloadComplete(downloadManagerId: Long): BrowserDownloadEntity? =
        withContext(Dispatchers.IO) {
            val dm = downloadManager ?: return@withContext null
            val existing = browserDao.findDownloadByManagerId(downloadManagerId) ?: return@withContext null
            val updated = querySingleManagerEntry(dm, existing) ?: return@withContext null
            browserDao.updateDownloadStatus(
                id = existing.id,
                status = updated.status,
                bytes = updated.bytesDownloaded,
                total = updated.totalBytes,
                localUri = updated.localUri
            )
            updated.takeIf { it.status == "COMPLETED" }
        }

    private fun querySingleManagerEntry(
        dm: DownloadManager,
        entity: BrowserDownloadEntity
    ): BrowserDownloadEntity? {
        val query = DownloadManager.Query().setFilterById(entity.downloadManagerId)
        var cursor: Cursor? = null
        return try {
            cursor = dm.query(query)
            if (cursor == null || !cursor.moveToFirst()) return null
            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val uriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

            val statusCode = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_PENDING
            val bytes = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
            val localUri = if (uriIdx >= 0) cursor.getString(uriIdx).orEmpty() else ""

            val mappedStatus = when (statusCode) {
                DownloadManager.STATUS_SUCCESSFUL -> "COMPLETED"
                DownloadManager.STATUS_FAILED -> "FAILED"
                DownloadManager.STATUS_RUNNING -> "RUNNING"
                DownloadManager.STATUS_PAUSED -> "RUNNING"
                else -> "PENDING"
            }

            entity.copy(
                status = mappedStatus,
                bytesDownloaded = bytes.coerceAtLeast(0L),
                totalBytes = total,
                localUri = localUri.ifBlank { entity.localUri }
            )
        } catch (_: Throwable) {
            null
        } finally {
            cursor?.close()
        }
    }
}
