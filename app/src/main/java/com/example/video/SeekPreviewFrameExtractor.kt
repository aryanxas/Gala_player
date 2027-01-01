package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memory-only, throttled seek-preview frame extractor for smooth scrubbing bubbles.
 * - Never writes any thumbnail frames to disk.
 * - Safely skips encrypted `galavault://` streams to uphold zero-trace vault privacy.
 */
class SeekPreviewFrameExtractor(context: Context) {
    private val appContext = context.applicationContext
    private val frameCache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private var activeVideoKey: String? = null
    private var retriever: MediaMetadataRetriever? = null

    private fun bucketMs(positionMs: Long): Long {
        val safe = positionMs.coerceAtLeast(0L)
        return (safe / BUCKET_INTERVAL_MS) * BUCKET_INTERVAL_MS
    }

    fun getCachedFrame(videoKey: String, positionMs: Long): Bitmap? =
        frameCache.get("$videoKey#${bucketMs(positionMs)}")

    suspend fun loadFrame(video: LocalVideoItem, positionMs: Long): Bitmap? {
        if (video.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME) {
            return null
        }
        val bucket = bucketMs(positionMs)
        val cacheKey = "${video.stableKey}#$bucket"
        frameCache.get(cacheKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            synchronized(this@SeekPreviewFrameExtractor) {
                frameCache.get(cacheKey)?.let { return@withContext it }
                runCatching {
                    if (activeVideoKey != video.stableKey || retriever == null) {
                        releaseRetrieverLocked()
                        val mmr = MediaMetadataRetriever()
                        mmr.setDataSource(appContext, video.contentUri)
                        retriever = mmr
                        activeVideoKey = video.stableKey
                    }
                    val mmr = retriever ?: return@runCatching null
                    val timeUs = bucket * 1000L
                    val raw = mmr.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        PREVIEW_WIDTH_PX,
                        PREVIEW_HEIGHT_PX
                    ) ?: mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { full ->
                            val scaled = Bitmap.createScaledBitmap(full, PREVIEW_WIDTH_PX, PREVIEW_HEIGHT_PX, true)
                            if (scaled !== full) full.recycle()
                            scaled
                        }
                    if (raw != null) {
                        frameCache.put(cacheKey, raw)
                    }
                    raw
                }.getOrNull()
            }
        }
    }

    private fun releaseRetrieverLocked() {
        runCatching { retriever?.release() }
        retriever = null
        activeVideoKey = null
    }

    fun clear() {
        synchronized(this) {
            releaseRetrieverLocked()
            frameCache.evictAll()
        }
    }

    companion object {
        private const val BUCKET_INTERVAL_MS = 2_000L
        private const val PREVIEW_WIDTH_PX = 224
        private const val PREVIEW_HEIGHT_PX = 126
        private const val MAX_CACHE_BYTES = 3 * 1024 * 1024 // 3 MB bounded LRU
    }
}
