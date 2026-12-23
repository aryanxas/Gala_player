package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "browser_shortcuts")
data class BrowserShortcutEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val accentHex: Long = 0xFF00E5FF,
    val sortOrder: Int = 0,
    val isSpeedDial: Boolean = true
)

@Entity(tableName = "browser_history")
data class BrowserHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val visitedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_downloads")
data class BrowserDownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val downloadManagerId: Long = -1L,
    val fileName: String,
    val url: String,
    val mimeType: String = "",
    val subfolder: String = "Gala Player",
    val status: String = "PENDING", // PENDING, RUNNING, COMPLETED, FAILED
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val localUri: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)
