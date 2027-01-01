package com.example.browser

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.PixelCopy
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
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory LRU + background JPEG cache of real WebView page screenshots (via PixelCopy
 * with software-draw fallback) for BOTH the Tab Switcher cards and History previews,
 * plus cached site favicons.
 * Secret/incognito tabs are strictly kept in memory only and never written to disk.
 */
object BrowserTabSnapshotCache {
    private const val MAX_CACHE_KB = 32 * 1024 // 32 MB
    private const val TARGET_WIDTH_PX = 420
    private const val MIN_CAPTURE_INTERVAL_MS = 900L
    private const val SNAPSHOT_DIR_NAME = "browser_tab_snapshots"
    private const val HISTORY_SNAPSHOT_DIR_NAME = "browser_history_snapshots"
    private const val MAX_HISTORY_FILES = 60

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastCaptureMs = ConcurrentHashMap<String, Long>()
    private val pendingHistoryLoads = ConcurrentHashMap.newKeySet<String>()

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val faviconCache = object : LruCache<String, Bitmap>(2 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun get(tabId: String): Bitmap? {
        if (tabId.isBlank()) return null
        return getValidBitmap(tabKey(tabId))
    }

    fun getForTab(tabId: String, url: String): Bitmap? {
        get(tabId)?.let { return it }
        if (url.isNotBlank()) return getForUrl(url)
        return null
    }

    fun getForUrl(url: String): Bitmap? {
        if (!isWebUrl(url)) return null
        return getValidBitmap(urlKey(url))
    }

    fun getFavicon(tabId: String, url: String): Bitmap? {
        if (tabId.isNotBlank()) {
            faviconCache.get("tab:$tabId")?.let { if (!it.isRecycled) return it }
        }
        val host = extractNormalizedHost(url)
        if (host.isNotBlank()) {
            faviconCache.get("host:$host")?.let { if (!it.isRecycled) return it }
        }
        return null
    }

    fun putFavicon(tabId: String, url: String, icon: Bitmap?, isSecret: Boolean) {
        if (icon == null || icon.isRecycled) return
        val copy = runCatching {
            val size = icon.width.coerceAtMost(icon.height).coerceIn(16, 96)
            Bitmap.createScaledBitmap(icon, size, size, true)
        }.getOrNull() ?: return
        if (tabId.isNotBlank()) {
            faviconCache.put("tab:$tabId", copy)
        }
        if (!isSecret) {
            val host = extractNormalizedHost(url)
            if (host.isNotBlank()) {
                faviconCache.put("host:$host", copy)
            }
        }
        _version.update { it + 1 }
    }

    /**
     * Captures a real GPU-accurate screenshot of [webView] using PixelCopy (API 26+)
     * with a fallback to software Canvas draw. Stores under [tabId] AND (for non-secret
     * web pages) under the normalized URL key so History previews also show screenshots.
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
        if (!isWebUrl(url)) return
        val w = webView.width
        val h = webView.height
        if (w < 64 || h < 64) return

        val now = System.currentTimeMillis()
        val prev = lastCaptureMs[tabId] ?: 0L
        if (!force && now - prev < MIN_CAPTURE_INTERVAL_MS) return
        lastCaptureMs[tabId] = now

        val scale = (TARGET_WIDTH_PX.toFloat() / w.toFloat()).coerceAtMost(0.68f)
        val outW = (w * scale).toInt().coerceAtLeast(140)
        val outH = (h * scale).toInt().coerceIn(180, 820)

        val hostActivity = findActivity(webView.context) ?: findActivity(context)
        val window = hostActivity?.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && window != null && webView.isAttachedToWindow) {
            val loc = IntArray(2)
            webView.getLocationInWindow(loc)
            val decorW = window.decorView.width
            val decorH = window.decorView.height
            val left = loc[0].coerceIn(0, (decorW - 1).coerceAtLeast(0))
            val top = loc[1].coerceIn(0, (decorH - 1).coerceAtLeast(0))
            val right = (loc[0] + w).coerceIn(left + 1, decorW.coerceAtLeast(left + 1))
            val bottom = (loc[1] + h).coerceIn(top + 1, decorH.coerceAtLeast(top + 1))
            val srcRect = Rect(left, top, right, bottom)
            if (srcRect.width() >= 64 && srcRect.height() >= 64) {
                val aspectH = ((srcRect.height().toFloat() / srcRect.width().toFloat()) * outW)
                    .toInt().coerceIn(180, 820)
                val targetBmp = runCatching {
                    Bitmap.createBitmap(outW, aspectH, Bitmap.Config.ARGB_8888)
                }.getOrNull()
                if (targetBmp != null) {
                    val requested = runCatching {
                        PixelCopy.request(
                            window,
                            srcRect,
                            targetBmp,
                            { copyResult ->
                                if (copyResult == PixelCopy.SUCCESS && !isMostlyBlank(targetBmp)) {
                                    storeBitmap(context, tabId, url, targetBmp, isSecret)
                                } else {
                                    targetBmp.recycle()
                                    captureSoftwareFallback(context, tabId, url, webView, outW, outH, scale, isSecret)
                                }
                            },
                            mainHandler
                        )
                        true
                    }.getOrDefault(false)
                    if (requested) return
                    targetBmp.recycle()
                }
            }
        }
        captureSoftwareFallback(context, tabId, url, webView, outW, outH, scale, isSecret)
    }

    private fun captureSoftwareFallback(
        context: Context,
        tabId: String,
        url: String,
        webView: WebView,
        outW: Int,
        outH: Int,
        scale: Float,
        isSecret: Boolean
    ) {
        val bitmap = runCatching {
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.BLACK)
            canvas.scale(scale, scale)
            // Note: WebView.draw(canvas) already handles scrollY internally.
            webView.draw(canvas)
            bmp
        }.getOrNull() ?: return

        if (isMostlyBlank(bitmap) && get(tabId) != null) {
            bitmap.recycle()
            return
        }
        storeBitmap(context, tabId, url, bitmap, isSecret)
    }

    private fun storeBitmap(
        context: Context,
        tabId: String,
        url: String,
        bitmap: Bitmap,
        isSecret: Boolean
    ) {
        // Keep compact RGB_565 copy in LRU to halve RAM usage
        val compact = if (bitmap.config != Bitmap.Config.RGB_565) {
            runCatching { bitmap.copy(Bitmap.Config.RGB_565, false) }.getOrNull()?.also {
                bitmap.recycle()
            } ?: bitmap
        } else bitmap

        memoryCache.put(tabKey(tabId), compact)
        if (!isSecret && isWebUrl(url)) {
            memoryCache.put(urlKey(url), compact)
        }
        _version.update { it + 1 }

        if (!isSecret) {
            val appCtx = context.applicationContext
            val urlHash = hashUrl(url)
            ioScope.launch {
                runCatching {
                    val tabDir = snapshotDir(appCtx)
                    if (!tabDir.exists()) tabDir.mkdirs()
                    FileOutputStream(snapshotFile(appCtx, tabId)).use { out ->
                        compact.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (isWebUrl(url)) {
                        val histDir = historySnapshotDir(appCtx)
                        if (!histDir.exists()) histDir.mkdirs()
                        FileOutputStream(File(histDir, "$urlHash.jpg")).use { out ->
                            compact.compress(Bitmap.CompressFormat.JPEG, 80, out)
                        }
                        pruneHistoryDirIfNeeded(histDir)
                    }
                }
            }
        }
    }

    /**
     * Quick 5x5 grid check to avoid overwriting real screenshots with blank pre-paint black/white frames.
     */
    private fun isMostlyBlank(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w < 10 || h < 10) return true
        val first = bmp.getPixel(w / 6, h / 6)
        var differentCount = 0
        for (xi in 1..5) {
            val x = (w * xi) / 6
            for (yi in 1..5) {
                val y = (h * yi) / 6
                val px = bmp.getPixel(x, y)
                val dr = kotlin.math.abs(Color.red(px) - Color.red(first))
                val dg = kotlin.math.abs(Color.green(px) - Color.green(first))
                val db = kotlin.math.abs(Color.blue(px) - Color.blue(first))
                if (dr + dg + db > 18) {
                    differentCount++
                    if (differentCount >= 2) return false
                }
            }
        }
        return true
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
                val decoded = decodeCompact(file)
                if (decoded != null) {
                    memoryCache.put(tabKey(id), decoded)
                    loadedAny = true
                }
            }
            if (loadedAny) _version.update { it + 1 }
        }
    }

    /**
     * Loads persisted history page screenshots asynchronously for visible history entries.
     */
    fun preloadHistorySnapshots(context: Context, urls: List<String>) {
        if (urls.isEmpty()) return
        val appCtx = context.applicationContext
        val missing = urls.asSequence()
            .filter { isWebUrl(it) }
            .distinct()
            .filter { getForUrl(it) == null }
            .map { it to hashUrl(it) }
            .filter { (_, h) -> pendingHistoryLoads.add(h) }
            .toList()
        if (missing.isEmpty()) return
        ioScope.launch {
            var loadedAny = false
            val histDir = historySnapshotDir(appCtx)
            for ((url, hash) in missing) {
                try {
                    val file = File(histDir, "$hash.jpg")
                    if (file.exists()) {
                        val decoded = decodeCompact(file)
                        if (decoded != null) {
                            memoryCache.put(urlKey(url), decoded)
                            loadedAny = true
                        }
                    }
                } finally {
                    pendingHistoryLoads.remove(hash)
                }
            }
            if (loadedAny) _version.update { it + 1 }
        }
    }

    fun remove(context: Context, tabId: String) {
        if (tabId.isBlank()) return
        lastCaptureMs.remove(tabId)
        memoryCache.remove(tabKey(tabId))
        faviconCache.remove("tab:$tabId")
        _version.update { it + 1 }
        val appCtx = context.applicationContext
        ioScope.launch {
            runCatching {
                val file = snapshotFile(appCtx, tabId)
                if (file.exists()) file.delete()
            }
        }
    }

    fun removeHistoryUrls(context: Context, urls: Collection<String>) {
        if (urls.isEmpty()) return
        val appCtx = context.applicationContext
        val hashes = urls.filter { isWebUrl(it) }.map { url ->
            memoryCache.remove(urlKey(url))
            hashUrl(url)
        }
        if (hashes.isNotEmpty()) {
            _version.update { it + 1 }
            ioScope.launch {
                val dir = historySnapshotDir(appCtx)
                hashes.forEach { h ->
                    runCatching { File(dir, "$h.jpg").takeIf { it.exists() }?.delete() }
                }
            }
        }
    }

    fun clearAll(context: Context, tabIds: Collection<String>? = null) {
        if (tabIds == null) {
            lastCaptureMs.clear()
            memoryCache.evictAll()
            faviconCache.evictAll()
            _version.update { it + 1 }
            val appCtx = context.applicationContext
            ioScope.launch {
                runCatching {
                    snapshotDir(appCtx).takeIf { it.exists() }?.deleteRecursively()
                    historySnapshotDir(appCtx).takeIf { it.exists() }?.deleteRecursively()
                }
            }
        } else {
            tabIds.forEach { remove(context, it) }
        }
    }

    private fun decodeCompact(file: File): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun pruneHistoryDirIfNeeded(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
        if (files.size <= MAX_HISTORY_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_HISTORY_FILES)
            .forEach { runCatching { it.delete() } }
    }

    private fun getValidBitmap(key: String): Bitmap? {
        val bmp = memoryCache.get(key) ?: return null
        return if (bmp.isRecycled) {
            memoryCache.remove(key)
            null
        } else bmp
    }

    private fun findActivity(context: Context?): Activity? {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    private fun isWebUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    private fun extractNormalizedHost(url: String): String {
        if (!isWebUrl(url)) return ""
        return BrowserShieldsEngine.normalizeHost(url)
    }

    private fun tabKey(tabId: String) = "tab:$tabId"
    private fun urlKey(url: String) = "url:${hashUrl(url)}"

    private fun hashUrl(url: String): String {
        val clean = url.trim().trimEnd('/')
        val bytes = MessageDigest.getInstance("SHA-1").digest(clean.toByteArray(Charsets.UTF_8))
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun snapshotDir(context: Context): File = File(context.cacheDir, SNAPSHOT_DIR_NAME)
    private fun historySnapshotDir(context: Context): File = File(context.cacheDir, HISTORY_SNAPSHOT_DIR_NAME)

    private fun snapshotFile(context: Context, tabId: String): File {
        val safeName = tabId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return File(snapshotDir(context), "$safeName.jpg")
    }
}
