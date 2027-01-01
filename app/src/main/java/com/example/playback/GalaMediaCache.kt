package com.example.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.example.share.DownloadTelemetryPolicy
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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

    /**
     * Checks whether at least [fraction] (default 50%) of [url] is already cached in SimpleCache.
     */
    fun isStreamPrefixCached(
        url: String,
        fraction: Float = DownloadTelemetryPolicy.PRELOAD_AUDIO_FRACTION
    ): Boolean {
        if (url.isBlank()) return false
        val cache = synchronized(lock) { simpleCache } ?: return false
        return runCatching {
            val cached = cache.getCachedBytes(url, 0L, Long.MAX_VALUE)
            val contentLen = ContentMetadata.getContentLength(cache.getContentMetadata(url))
            val target = DownloadTelemetryPolicy.computeHalfPreloadBytes(contentLen, fraction)
            cached >= target && cached >= MIN_CACHED_BYTES
        }.getOrDefault(false)
    }

    /**
     * Preloads the first [fraction] (default 50%) of an HTTP/HTTPS audio stream directly into
     * Media3 [SimpleCache] under the exact same URI key used by ExoPlayer during playback.
     * Supports cooperative coroutine cancellation when the user skips tracks or changes the slider.
     * Returns `true` when at least the target prefix is cached locally.
     */
    suspend fun preloadStreamPrefix(
        url: String,
        fraction: Float = DownloadTelemetryPolicy.PRELOAD_AUDIO_FRACTION,
        userAgent: String,
        refererUrl: String = "",
        onProgress: (Float) -> Unit = {}
    ): Boolean {
        if (url.isBlank() || url.contains(".m3u8", ignoreCase = true)) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val cache = getOrCreateCache() ?: return false
        if (isStreamPrefixCached(url, fraction)) {
            onProgress(1f)
            return true
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
            .apply {
                val lowerUrl = url.lowercase()
                if (refererUrl.isNotBlank() && !lowerUrl.contains("googlevideo.com")) {
                    setDefaultRequestProperties(mapOf("Referer" to refererUrl))
                }
            }
        val cacheDataSource = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpFactory)
            .setCacheWriteDataSinkFactory(
                CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(CACHE_FRAGMENT_BYTES)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSource()

        val buffer = ByteArray(32 * 1024)
        var totalRead = 0L
        var targetBytes = DownloadTelemetryPolicy.DEFAULT_HALF_PRELOAD_FALLBACK_BYTES
        return try {
            val dataSpec = DataSpec(Uri.parse(url))
            val contentLength = cacheDataSource.open(dataSpec)
            val resolvedLength = if (contentLength != C.LENGTH_UNSET.toLong() && contentLength > 0L) {
                contentLength
            } else {
                ContentMetadata.getContentLength(cache.getContentMetadata(url))
            }
            targetBytes = DownloadTelemetryPolicy.computeHalfPreloadBytes(resolvedLength, fraction)

            // If we already have enough cached from an earlier pass, short-circuit cleanly
            val alreadyCached = runCatching { cache.getCachedBytes(url, 0L, Long.MAX_VALUE) }.getOrDefault(0L)
            if (alreadyCached >= targetBytes && alreadyCached >= MIN_CACHED_BYTES) {
                onProgress(1f)
                return true
            }

            var lastReported = 0f
            while (totalRead < targetBytes) {
                currentCoroutineContext().ensureActive()
                val toRead = minOf(buffer.size.toLong(), targetBytes - totalRead).toInt()
                val read = cacheDataSource.read(buffer, 0, toRead)
                if (read == C.RESULT_END_OF_INPUT) break
                if (read > 0) {
                    totalRead += read
                    val pct = (totalRead.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                    if (pct - lastReported >= 0.08f || pct >= 1f) {
                        lastReported = pct
                        onProgress(pct)
                    }
                }
            }
            val finalCached = runCatching { cache.getCachedBytes(url, 0L, Long.MAX_VALUE) }.getOrDefault(totalRead)
            val done = finalCached >= MIN_CACHED_BYTES && (totalRead >= targetBytes * 0.9f || finalCached >= targetBytes * 0.9f)
            if (done) onProgress(1f)
            done
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { cacheDataSource.close() }
        }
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
