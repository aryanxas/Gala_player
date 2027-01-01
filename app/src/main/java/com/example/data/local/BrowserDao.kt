package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserDao {
    // --- Shortcuts & Bookmarks ---
    @Query("SELECT * FROM browser_shortcuts ORDER BY sortOrder ASC, title ASC")
    fun observeAllShortcuts(): Flow<List<BrowserShortcutEntity>>

    @Query("SELECT * FROM browser_shortcuts ORDER BY sortOrder ASC, title ASC")
    suspend fun getAllShortcutsOnce(): List<BrowserShortcutEntity>

    @Query("SELECT * FROM browser_shortcuts WHERE url = :url LIMIT 1")
    suspend fun findShortcutByUrl(url: String): BrowserShortcutEntity?

    @Query("SELECT MAX(sortOrder) FROM browser_shortcuts")
    suspend fun getMaxShortcutSortOrder(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShortcut(shortcut: BrowserShortcutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShortcuts(shortcuts: List<BrowserShortcutEntity>)

    @Query("DELETE FROM browser_shortcuts WHERE id = :id")
    suspend fun deleteShortcutById(id: String)

    @Query("DELETE FROM browser_shortcuts WHERE url = :url")
    suspend fun deleteShortcutByUrl(url: String)

    // --- History ---
    @Query("SELECT * FROM browser_history ORDER BY visitedAtMs DESC LIMIT 300")
    fun observeHistory(): Flow<List<BrowserHistoryEntity>>

    @Query("SELECT * FROM browser_history ORDER BY visitedAtMs DESC, id DESC LIMIT 1")
    suspend fun getLatestHistoryOnce(): BrowserHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: BrowserHistoryEntity)

    @Query(
        "DELETE FROM browser_history WHERE id NOT IN (SELECT id FROM browser_history ORDER BY visitedAtMs DESC, id DESC LIMIT :keepCount)"
    )
    suspend fun pruneHistoryToLimit(keepCount: Int = 500)

    @Query("DELETE FROM browser_history WHERE id = :id")
    suspend fun deleteHistoryItem(id: Long)

    @Query("DELETE FROM browser_history WHERE url = :url")
    suspend fun deleteHistoryByUrl(url: String)

    @Query("DELETE FROM browser_history")
    suspend fun clearAllHistory()

    // --- Downloads ---
    @Query("SELECT * FROM browser_downloads ORDER BY createdAtMs DESC LIMIT 200")
    fun observeDownloads(): Flow<List<BrowserDownloadEntity>>

    @Query("SELECT * FROM browser_downloads WHERE id = :id LIMIT 1")
    suspend fun findDownloadById(id: Long): BrowserDownloadEntity?

    @Query("SELECT * FROM browser_downloads WHERE downloadManagerId = :dmId LIMIT 1")
    suspend fun findDownloadByManagerId(dmId: Long): BrowserDownloadEntity?

    @Query("SELECT * FROM browser_downloads WHERE UPPER(status) IN ('PENDING', 'QUEUED', 'RUNNING', 'PAUSED')")
    suspend fun getActiveDownloadsOnce(): List<BrowserDownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownload(record: BrowserDownloadEntity): Long

    @Query(
        "UPDATE browser_downloads SET status = :status, bytesDownloaded = :bytes, totalBytes = :total, localUri = :localUri WHERE id = :id"
    )
    suspend fun updateDownloadStatus(
        id: Long,
        status: String,
        bytes: Long,
        total: Long,
        localUri: String
    )

    @Query("DELETE FROM browser_downloads WHERE id = :id")
    suspend fun deleteDownloadRecord(id: Long)

    @Query("DELETE FROM browser_downloads WHERE UPPER(status) = 'COMPLETED'")
    suspend fun deleteCompletedDownloads()

    @Query("DELETE FROM browser_downloads")
    suspend fun clearAllDownloadRecords()
}
