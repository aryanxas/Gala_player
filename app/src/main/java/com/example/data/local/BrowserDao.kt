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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history WHERE id = :id")
    suspend fun deleteHistoryItem(id: Long)

    @Query("DELETE FROM browser_history")
    suspend fun clearAllHistory()

    // --- Downloads ---
    @Query("SELECT * FROM browser_downloads ORDER BY createdAtMs DESC LIMIT 200")
    fun observeDownloads(): Flow<List<BrowserDownloadEntity>>

    @Query("SELECT * FROM browser_downloads WHERE downloadManagerId = :dmId LIMIT 1")
    suspend fun findDownloadByManagerId(dmId: Long): BrowserDownloadEntity?

    @Query("SELECT * FROM browser_downloads WHERE status IN ('PENDING', 'RUNNING')")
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

    @Query("DELETE FROM browser_downloads")
    suspend fun clearAllDownloadRecords()
}
