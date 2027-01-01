package com.example.share

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class ShareTaskStatus { RUNNING, COMPLETED, FAILED }

data class ShareDownloadTask(
    val id: String,
    val title: String,
    val fileName: String,
    val category: ShareFormatCategory,
    val isSubtitle: Boolean = false,
    val status: ShareTaskStatus = ShareTaskStatus.RUNNING,
    val stageLabel: String = "Starting…",
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val displayPath: String = "",
    val contentUri: String = "",
    val errorMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val isRunning: Boolean get() = status == ShareTaskStatus.RUNNING
    val telemetryLine: String
        get() = DownloadTelemetryPolicy.formatSpeedAndEta(speedBytesPerSec, etaSeconds)
}

/**
 * App-scoped background download manager for shared YouTube / Instagram / Facebook / Web media.
 * Keeps downloads running when the overlay auto-closes and redirects to Video Player,
 * emits live progress/speed/ETA for Video Player, Playlists, and Browser bars,
 * and posts clickable notifications routing directly to the target screen.
 */
class ShareMediaDownloadManager(context: Context) {
    private val appContext = context.applicationContext
    private val repository = ShareMediaRepository(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tasks = MutableStateFlow<List<ShareDownloadTask>>(emptyList())
    val tasks: StateFlow<List<ShareDownloadTask>> = _tasks.asStateFlow()

    private val _completedVideoTick = MutableStateFlow(0)
    val completedVideoTick: StateFlow<Int> = _completedVideoTick.asStateFlow()

    init {
        ensureNotificationChannel()
    }

    fun startFormatDownload(
        media: ResolvedShareMedia,
        option: ShareFormatOption,
        onFinished: ((Result<ShareDownloadProgress.Success>) -> Unit)? = null
    ): String {
        val taskId = UUID.randomUUID().toString()
        val label = when (option.category) {
            ShareFormatCategory.VIDEO -> "Downloading video…"
            ShareFormatCategory.MUSIC -> "Downloading audio…"
            ShareFormatCategory.IMAGE -> "Downloading image…"
        }
        val initial = ShareDownloadTask(
            id = taskId,
            title = media.title.ifBlank { option.title },
            fileName = "${ShareMediaLinkParser.sanitizeFileName(media.title)}.${option.extension}",
            category = option.category,
            stageLabel = label,
            progress = 0.02f
        )
        _tasks.update { listOf(initial) + it.take(19) }
        postProgressNotification(initial)

        scope.launch {
            var lastNotifMs = 0L
            val res = repository.downloadFormat(media, option) { prog ->
                updateTask(taskId) { cur ->
                    cur.copy(
                        stageLabel = prog.label,
                        progress = prog.progress,
                        bytesDownloaded = prog.bytesDownloaded,
                        totalBytes = prog.totalBytes,
                        speedBytesPerSec = prog.speedBytesPerSec,
                        etaSeconds = prog.etaSeconds
                    )
                }
                val now = System.currentTimeMillis()
                if (now - lastNotifMs >= 550L) {
                    lastNotifMs = now
                    _tasks.value.firstOrNull { it.id == taskId }?.let(::postProgressNotification)
                }
            }
            res.fold(
                onSuccess = { done ->
                    updateTask(taskId) { cur ->
                        cur.copy(
                            status = ShareTaskStatus.COMPLETED,
                            stageLabel = "Saved",
                            progress = 1f,
                            fileName = done.fileName,
                            displayPath = done.displayPath,
                            contentUri = done.contentUri,
                            speedBytesPerSec = 0L,
                            etaSeconds = 0L
                        )
                    }
                    if (option.category == ShareFormatCategory.VIDEO) {
                        _completedVideoTick.update { it + 1 }
                    }
                    _tasks.value.firstOrNull { it.id == taskId }?.let(::postCompletedNotification)
                },
                onFailure = { err ->
                    updateTask(taskId) { cur ->
                        cur.copy(
                            status = ShareTaskStatus.FAILED,
                            stageLabel = "Failed",
                            errorMessage = err.message ?: "Download failed",
                            speedBytesPerSec = 0L,
                            etaSeconds = -1L
                        )
                    }
                    _tasks.value.firstOrNull { it.id == taskId }?.let(::postFailedNotification)
                }
            )
            onFinished?.invoke(res)
        }
        return taskId
    }

    fun startSubtitleDownload(
        media: ResolvedShareMedia,
        subtitle: ShareSubtitleOption,
        onFinished: ((Result<ShareDownloadProgress.Success>) -> Unit)? = null
    ): String {
        val taskId = UUID.randomUUID().toString()
        val initial = ShareDownloadTask(
            id = taskId,
            title = "${media.title} (${subtitle.languageName})",
            fileName = "${ShareMediaLinkParser.sanitizeFileName(media.title)}.${subtitle.formatExtension}",
            category = ShareFormatCategory.VIDEO,
            isSubtitle = true,
            stageLabel = "Downloading subtitles…",
            progress = 0.08f
        )
        _tasks.update { listOf(initial) + it.take(19) }
        postProgressNotification(initial)

        scope.launch {
            val res = repository.downloadSubtitle(media, subtitle) { prog ->
                updateTask(taskId) { cur ->
                    cur.copy(
                        stageLabel = prog.label,
                        progress = prog.progress,
                        bytesDownloaded = prog.bytesDownloaded,
                        totalBytes = prog.totalBytes,
                        speedBytesPerSec = prog.speedBytesPerSec,
                        etaSeconds = prog.etaSeconds
                    )
                }
            }
            res.fold(
                onSuccess = { done ->
                    updateTask(taskId) { cur ->
                        cur.copy(
                            status = ShareTaskStatus.COMPLETED,
                            stageLabel = "Saved",
                            progress = 1f,
                            fileName = done.fileName,
                            displayPath = done.displayPath,
                            contentUri = done.contentUri,
                            speedBytesPerSec = 0L,
                            etaSeconds = 0L
                        )
                    }
                    _tasks.value.firstOrNull { it.id == taskId }?.let(::postCompletedNotification)
                },
                onFailure = { err ->
                    updateTask(taskId) { cur ->
                        cur.copy(
                            status = ShareTaskStatus.FAILED,
                            stageLabel = "Failed",
                            errorMessage = err.message ?: "Subtitle download failed",
                            speedBytesPerSec = 0L,
                            etaSeconds = -1L
                        )
                    }
                    _tasks.value.firstOrNull { it.id == taskId }?.let(::postFailedNotification)
                }
            )
            onFinished?.invoke(res)
        }
        return taskId
    }

    fun dismissTask(taskId: String) {
        _tasks.update { list -> list.filterNot { it.id == taskId } }
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.isRunning } }
    }

    private fun updateTask(id: String, transform: (ShareDownloadTask) -> ShareDownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    private fun targetRouteFor(task: ShareDownloadTask): String = when {
        task.category == ShareFormatCategory.VIDEO -> GalaNotificationRoutes.DEST_VIDEOS
        task.category == ShareFormatCategory.MUSIC -> GalaNotificationRoutes.DEST_PLAYLISTS
        else -> GalaNotificationRoutes.DEST_BROWSER_DOWNLOADS
    }

    private fun notificationPendingIntent(task: ShareDownloadTask): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(GalaNotificationRoutes.EXTRA_NAVIGATE_DESTINATION, targetRouteFor(task))
        }
        return PendingIntent.getActivity(
            appContext,
            task.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(SHARE_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        SHARE_CHANNEL_ID,
                        "Shared Media Downloads",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { description = "Live progress for shared video, audio, and image downloads" }
                )
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return runCatching { NotificationManagerCompat.from(appContext).areNotificationsEnabled() }.getOrDefault(false)
    }

    private fun notifId(taskId: String): Int = SHARE_NOTIF_BASE + (taskId.hashCode() and 0x0FFF)

    @SuppressLint("MissingPermission")
    private fun postProgressNotification(task: ShareDownloadTask) {
        if (!canPostNotifications()) return
        runCatching {
            val pct = (task.progress * 100f).toInt().coerceIn(0, 100)
            val telemetry = task.telemetryLine
            val text = buildString {
                append("$pct% · ${task.stageLabel}")
                if (telemetry.isNotBlank()) append(" · $telemetry")
            }
            val notif = NotificationCompat.Builder(appContext, SHARE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(task.title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, pct, task.progress <= 0.03f)
                .setContentIntent(notificationPendingIntent(task))
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId(task.id), notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postCompletedNotification(task: ShareDownloadTask) {
        if (!canPostNotifications()) return
        runCatching {
            val notif = NotificationCompat.Builder(appContext, SHARE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Download complete")
                .setContentText("${task.title} · ${task.displayPath}")
                .setAutoCancel(true)
                .setContentIntent(notificationPendingIntent(task))
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId(task.id), notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postFailedNotification(task: ShareDownloadTask) {
        if (!canPostNotifications()) return
        runCatching {
            val notif = NotificationCompat.Builder(appContext, SHARE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Download failed")
                .setContentText("${task.title}: ${task.errorMessage}")
                .setAutoCancel(true)
                .setContentIntent(notificationPendingIntent(task))
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId(task.id), notif)
        }
    }

    companion object {
        private const val SHARE_CHANNEL_ID = "gala_shared_downloads"
        private const val SHARE_NOTIF_BASE = 9100
    }
}
