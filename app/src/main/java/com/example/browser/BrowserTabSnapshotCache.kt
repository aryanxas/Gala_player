package com.example.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory LRU + background JPEG cache of real WebView page snapshots for the tab switcher.
 * Secret/incognito tabs are strictly kept in memory only and never written to disk.
 */
object BrowserTabSnapshotCache {
    private const val MAX_CACHE_KB = 24 * 1024 // 24 MB
    private const val TARGET_WIDTH_PX = 380
    private const val MIN_CAPTURE_INTERVAL_MS = 1_200L
    private const val SNAPSHOT_DIR_NAME = "browser_tab_snapshots"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastCaptureMs = ConcurrentHashMap<String, Long>()

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun get(tabId: String): Bitmap? {
        if (tabId.isBlank()) return null
        val bmp = memoryCache.get(tabId) ?: return null
        return if (bmp.isRecycled) {
            memoryCache.remove(tabId)
            null
        } else bmp
    }

    /**
     * Captures a downscaled RGB_565 snapshot of the given [webView] on the UI thread.
     * Writes to app cache directory asynchronously for non-secret tabs so thumbnails survive restarts.
     */
    fun capture(
        context: Context,
        tabId: String,
        webView: WebView?,
        isSecret: Boolean,
        force: Boolean = false
    ) {
        if (tabId.isBlank() || webView == null) return
        val url = webView.url.orEmpty()
        if (url.isBlank() || url == "about:blank") return
        val w = webView.width
        val h = webView.height
        if (w < 64 || h < 64) return

        val now = System.currentTimeMillis()
        val prev = lastCaptureMs[tabId] ?: 0L
        if (!force && now - prev < MIN_CAPTURE_INTERVAL_MS) return
        lastCaptureMs[tabId] = now

        val scale = (TARGET_WIDTH_PX.toFloat() / w.toFloat()).coerceAtMost(0.65f)
        val outW = (w * scale).toInt().coerceAtLeast(120)
        val outH = (h * scale).toInt().coerceIn(140, 760)

        val bitmap = runCatching {
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.drawColor(android.graphics.Color.BLACK)
            canvas.scale(scale, scale)
            canvas.translate(0f, -webView.scrollY.toFloat())
            webView.draw(canvas)
            bmp
        }.getOrNull() ?: return

        memoryCache.put(tabId, bitmap)
        _version.update { it + 1 }

        if (!isSecret) {
            val appCtx = context.applicationContext
            ioScope.launch {
                runCatching {
                    val dir = snapshotDir(appCtx)
                    if (!dir.exists()) dir.mkdirs()
                    val file = snapshotFile(appCtx, tabId)
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
                    }
                }
            }
        }
    }

    /**
     * Loads persisted thumbnails for restored normal tabs asynchronously from app cache.
     */
    fun preloadFromDisk(context: Context, tabIds: List<String>) {
        if (tabIds.isEmpty()) return
        val appCtx = context.applicationContext
        ioScope.launch {
            var loadedAny = false
            for (id in tabIds) {
                if (get(id) != null) continue
                val file = snapshotFile(appCtx, id)
                if (!file.exists()) continue
                val decoded = runCatching {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                }.getOrNull()
                if (decoded != null) {
                    memoryCache.put(id, decoded)
                    loadedAny = true
                }
            }
            if (loadedAny) {
                _version.update { it + 1 }
            }
        }
    }

    fun remove(context: Context, tabId: String) {
        if (tabId.isBlank()) return
        lastCaptureMs.remove(tabId)
        memoryCache.remove(tabId)
        _version.update { it + 1 }
        val appCtx = context.applicationContext
        ioScope.launch {
            runCatching {
                val file = snapshotFile(appCtx, tabId)
                if (file.exists()) file.delete()
            }
        }
    }

    fun clearAll(context: Context, tabIds: Collection<String>? = null) {
        if (tabIds == null) {
            lastCaptureMs.clear()
            memoryCache.evictAll()
            _version.update { it + 1 }
            val appCtx = context.applicationContext
            ioScope.launch {
                runCatching {
                    val dir = snapshotDir(appCtx)
                    if (dir.exists()) dir.deleteRecursively()
                }
            }
        } else {
            tabIds.forEach { remove(context, it) }
        }
    }

    private fun snapshotDir(context: Context): File = File(context.cacheDir, SNAPSHOT_DIR_NAME)

    private fun snapshotFile(context: Context, tabId: String): File {
        val safeName = tabId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return File(snapshotDir(context), "$safeName.jpg")
    }
}
