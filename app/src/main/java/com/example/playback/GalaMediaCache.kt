package com.example.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * In-app LRU offline media cache backed by Media3 [SimpleCache] in app-private storage.
 * - Automatically caches streamed HTTP/HTTPS tracks up to the configured size cap.
 * - Uses [CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR] so cache failures never break playback.
 * - Local `content://` and `file://` tracks bypass the cache completely.
 */
@UnstableApi
class GalaMediaCache(
    private val context: Context,
    initialMaxMb: Int = 500
) {
    private val cacheDir = File(context.applicationContext.filesDir, CACHE_DIR_NAME)
    private val lock = Any()

    @Volatile
    private var maxBytes: Long = initialMaxMb.coerceIn(100, 4096).toLong() * MB

    private var evictor: ResizableLruCacheEvictor? = null
    private var simpleCache: SimpleCache? = null
    private var databaseProvider: StandaloneDatabaseProvider? = null

    fun getOrCreateCache(): SimpleCache? = synchronized(lock) {
        simpleCache?.let { return it }
        return runCatching {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val dbProvider = databaseProvider ?: StandaloneDatabaseProvider(context.applicationContext).also {
                databaseProvider = it
            }
            val lruEvictor = ResizableLruCacheEvictor(maxBytes)
            evictor = lruEvictor
            SimpleCache(cacheDir, lruEvictor, dbProvider).also {
                simpleCache = it
            }
        }.getOrNull()
    }

    /** Updates the configured cache cap in megabytes safely even while a stream is actively caching. */
    fun updateMaxSizeMb(newMaxMb: Int) = synchronized(lock) {
        val clamped = newMaxMb.coerceIn(100, 4096).toLong() * MB
        if (clamped == maxBytes) return@synchronized
        maxBytes = clamped
        evictor?.updateMaxBytes(clamped)
        if (simpleCache == null) {
            trimDirectoryIfNeeded(maxBytes)
        }
    }

    private class ResizableLruCacheEvictor(initialMaxBytes: Long) : androidx.media3.datasource.cache.CacheEvictor {
        @Volatile
        private var currentMaxBytes: Long = initialMaxBytes
        @Volatile
        private var delegate = LeastRecentlyUsedCacheEvictor(initialMaxBytes)

        fun updateMaxBytes(newMaxBytes: Long) {
            currentMaxBytes = newMaxBytes
            delegate = LeastRecentlyUsedCacheEvictor(newMaxBytes)
        }

        override fun requiresCacheSpanTouches(): Boolean = delegate.requiresCacheSpanTouches()
        override fun onCacheInitialized() = delegate.onCacheInitialized()
        override fun onStartFile(cache: androidx.media3.datasource.cache.Cache, key: String, position: Long, length: Long) {
            delegate.onStartFile(cache, key, position, length)
        }
        override fun onSpanAdded(cache: androidx.media3.datasource.cache.Cache, span: androidx.media3.datasource.cache.CacheSpan) {
            delegate.onSpanAdded(cache, span)
        }
        override fun onSpanRemoved(cache: androidx.media3.datasource.cache.Cache, span: androidx.media3.datasource.cache.CacheSpan) {
            delegate.onSpanRemoved(cache, span)
        }
        override fun onSpanTouched(
            cache: androidx.media3.datasource.cache.Cache,
            oldSpan: androidx.media3.datasource.cache.CacheSpan,
            newSpan: androidx.media3.datasource.cache.CacheSpan
        ) {
            delegate.onSpanTouched(cache, oldSpan, newSpan)
        }
    }

    fun getMaxSizeMb(): Int = (maxBytes / MB).toInt()

    fun cacheSizeBytes(): Long = synchronized(lock) {
        val live = simpleCache?.cacheSpace
        if (live != null && live >= 0L) return live
        return runCatching {
            if (!cacheDir.exists()) 0L
            else cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    /** Returns true when a meaningful chunk (> 64 KB) or full stream for [url] is already cached locally. */
    fun isUrlCached(url: String): Boolean {
        if (url.isBlank()) return false
        val cache = synchronized(lock) { simpleCache } ?: return false
        return runCatching {
            val cached = cache.getCachedBytes(url, 0L, Long.MAX_VALUE)
            cached >= MIN_CACHED_BYTES
        }.getOrDefault(false)
    }

    fun clearAll() = synchronized(lock) {
        val existing = simpleCache
        if (existing != null) {
            runCatching {
                existing.keys.toList().forEach { key ->
                    runCatching { existing.removeResource(key) }
                }
            }
        } else {
            runCatching {
                if (cacheDir.exists()) cacheDir.deleteRecursively()
                cacheDir.mkdirs()
            }
        }
    }

    /**
     * Builds a [DataSource.Factory] that routes HTTP/HTTPS requests through [SimpleCache]
     * while passing local file/content URIs directly to [upstreamFactory].
     */
    fun wrapDataSourceFactory(upstreamFactory: DataSource.Factory): DataSource.Factory {
        return DataSource.Factory {
            val cache = getOrCreateCache()
            if (cache == null) {
                upstreamFactory.createDataSource()
            } else {
                val localSource = upstreamFactory.createDataSource()
                val cachedSource = CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(upstreamFactory)
                    .setCacheWriteDataSinkFactory(
                        CacheDataSink.Factory()
                            .setCache(cache)
                            .setFragmentSize(CACHE_FRAGMENT_BYTES)
                    )
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
                SchemeRoutingDataSource(local = localSource, remote = cachedSource)
            }
        }
    }

    private fun trimDirectoryIfNeeded(targetBytes: Long) {
        runCatching {
            if (!cacheDir.exists()) return
            val files = cacheDir.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }.toList()
            var total = files.sumOf { it.length() }
            for (file in files) {
                if (total <= targetBytes) break
                val len = file.length()
                if (file.delete()) total -= len
            }
        }
    }

    private class SchemeRoutingDataSource(
        private val local: DataSource,
        private val remote: DataSource
    ) : DataSource {
        private var active: DataSource = local

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            local.addTransferListener(transferListener)
            remote.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
            active = if (scheme == "http" || scheme == "https") remote else local
            return active.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            active.read(buffer, offset, length)

        override fun getUri(): Uri? = active.uri

        override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

        override fun close() {
            active.close()
        }
    }

    fun release() = synchronized(lock) {
        runCatching { simpleCache?.release() }
        simpleCache = null
        evictor = null
    }

    companion object {
        private const val CACHE_DIR_NAME = "offline_media_cache"
        private const val MB = 1024L * 1024L
        private const val CACHE_FRAGMENT_BYTES = 5L * MB
        private const val MIN_CACHED_BYTES = 64L * 1024L
    }
}
