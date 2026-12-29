package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class PerformanceSnapshot(
    val appStartEpochMs: Long = 0L,
    val coldStartupMs: Long = -1L,
    val warmStartupMs: Long = -1L,
    val lastFeedLoadMs: Long = -1L,
    val lastRecommendationGenMs: Long = -1L,
    val lastPaginationMs: Long = -1L,
    val lastPlaybackStartMs: Long = -1L,
    val playbackBufferCount: Int = 0,
    val lastBufferDurationMs: Long = -1L,
    val artworkMemHits: Int = 0,
    val artworkDiskHits: Int = 0,
    val artworkNetworkLoads: Int = 0,
    val artworkErrors: Int = 0,
    val networkRequests: Int = 0,
    val networkCacheHits: Int = 0,
    val networkDeduped: Int = 0,
    val networkErrors: Int = 0,
    val dbQueryCount: Int = 0,
    val lastDbQueryMs: Long = -1L,
    val avgDbQueryMs: Double = -1.0,
    val droppedFrames: Int = 0,
    val totalFrames: Int = 0,
    val usedJavaHeapMb: Double = 0.0,
    val maxJavaHeapMb: Double = 0.0,
    val nativeHeapMb: Double = 0.0,
    val availableSystemMb: Long = -1L
) {
    val artworkTotalLoads: Int get() = artworkMemHits + artworkDiskHits + artworkNetworkLoads
    val artworkCacheHitRatePct: Double
        get() = if (artworkTotalLoads > 0) {
            ((artworkMemHits + artworkDiskHits).toDouble() / artworkTotalLoads.toDouble()) * 100.0
        } else -1.0
    val networkCacheHitRatePct: Double
        get() {
            val total = networkRequests + networkCacheHits + networkDeduped
            return if (total > 0) {
                ((networkCacheHits + networkDeduped).toDouble() / total.toDouble()) * 100.0
            } else -1.0
        }
}

/**
 * Lightweight, zero-overhead real telemetry collector for the Developer Performance Diagnostics
 * screen. Records only actual measured timings and counts — never fabricates values.
 */
object PerformanceTracker {
    private val appStartWallMs = AtomicLong(0L)
    private val appStartElapsedMs = AtomicLong(0L)
    private val coldStartupMs = AtomicLong(-1L)
    private val warmStartupMs = AtomicLong(-1L)
    private val lastFeedLoadMs = AtomicLong(-1L)
    private val lastRecommendationGenMs = AtomicLong(-1L)
    private val lastPaginationMs = AtomicLong(-1L)
    private val lastPlaybackStartMs = AtomicLong(-1L)
    private val playbackBufferCount = AtomicInteger(0)
    private val lastBufferDurationMs = AtomicLong(-1L)

    private val artworkMemHits = AtomicInteger(0)
    private val artworkDiskHits = AtomicInteger(0)
    private val artworkNetworkLoads = AtomicInteger(0)
    private val artworkErrors = AtomicInteger(0)

    private val networkRequests = AtomicInteger(0)
    private val networkCacheHits = AtomicInteger(0)
    private val networkDeduped = AtomicInteger(0)
    private val networkErrors = AtomicInteger(0)

    private val dbQueryCount = AtomicInteger(0)
    private val dbTotalQueryMs = AtomicLong(0L)
    private val lastDbQueryMs = AtomicLong(-1L)

    private val droppedFrames = AtomicInteger(0)
    private val totalFrames = AtomicInteger(0)

    private val _snapshot = MutableStateFlow(PerformanceSnapshot())
    val snapshot: StateFlow<PerformanceSnapshot> = _snapshot.asStateFlow()

    fun markAppStart() {
        if (appStartElapsedMs.compareAndSet(0L, android.os.SystemClock.elapsedRealtime())) {
            appStartWallMs.set(System.currentTimeMillis())
        }
    }

    fun markFirstHomeRendered() {
        val start = appStartElapsedMs.get()
        if (start <= 0L) return
        if (coldStartupMs.get() < 0L) {
            val delta = (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(0L)
            coldStartupMs.compareAndSet(-1L, delta)
        }
    }

    fun recordWarmStartup(durationMs: Long) {
        if (durationMs >= 0L) warmStartupMs.set(durationMs)
    }

    fun recordFeedLoad(durationMs: Long) {
        if (durationMs >= 0L) lastFeedLoadMs.set(durationMs)
    }

    fun recordRecommendationGen(durationMs: Long) {
        if (durationMs >= 0L) lastRecommendationGenMs.set(durationMs)
    }

    fun recordPagination(durationMs: Long) {
        if (durationMs >= 0L) lastPaginationMs.set(durationMs)
    }

    fun recordPlaybackStart(durationMs: Long) {
        if (durationMs >= 0L) lastPlaybackStartMs.set(durationMs)
    }

    fun recordBufferEvent(durationMs: Long) {
        playbackBufferCount.incrementAndGet()
        if (durationMs >= 0L) lastBufferDurationMs.set(durationMs)
    }

    fun recordArtworkMemHit() { artworkMemHits.incrementAndGet() }
    fun recordArtworkDiskHit() { artworkDiskHits.incrementAndGet() }
    fun recordArtworkNetworkLoad() { artworkNetworkLoads.incrementAndGet() }
    fun recordArtworkError() { artworkErrors.incrementAndGet() }

    fun recordNetworkRequest() { networkRequests.incrementAndGet() }
    fun recordNetworkCacheHit() { networkCacheHits.incrementAndGet() }
    fun recordNetworkDeduped() { networkDeduped.incrementAndGet() }
    fun recordNetworkError() { networkErrors.incrementAndGet() }

    fun recordDbQuery(durationMs: Long) {
        val safe = durationMs.coerceAtLeast(0L)
        dbQueryCount.incrementAndGet()
        dbTotalQueryMs.addAndGet(safe)
        lastDbQueryMs.set(safe)
    }

    fun recordFrame(frameDurationMs: Long, budgetMs: Long = 17L) {
        totalFrames.incrementAndGet()
        if (frameDurationMs > budgetMs) {
            droppedFrames.incrementAndGet()
        }
    }

    fun resetFrameCounters() {
        droppedFrames.set(0)
        totalFrames.set(0)
    }

    fun captureSnapshot(context: Context? = null): PerformanceSnapshot {
        val runtime = Runtime.getRuntime()
        val usedJavaMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)
        val maxJavaMb = runtime.maxMemory() / (1024.0 * 1024.0)
        val nativeMb = runCatching { Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0) }.getOrDefault(0.0)
        val availSysMb = runCatching {
            val am = context?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching -1L
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.availMem / (1024L * 1024L)
        }.getOrDefault(-1L)

        val qCount = dbQueryCount.get()
        val avgQ = if (qCount > 0) dbTotalQueryMs.get().toDouble() / qCount.toDouble() else -1.0

        val snap = PerformanceSnapshot(
            appStartEpochMs = appStartWallMs.get(),
            coldStartupMs = coldStartupMs.get(),
            warmStartupMs = warmStartupMs.get(),
            lastFeedLoadMs = lastFeedLoadMs.get(),
            lastRecommendationGenMs = lastRecommendationGenMs.get(),
            lastPaginationMs = lastPaginationMs.get(),
            lastPlaybackStartMs = lastPlaybackStartMs.get(),
            playbackBufferCount = playbackBufferCount.get(),
            lastBufferDurationMs = lastBufferDurationMs.get(),
            artworkMemHits = artworkMemHits.get(),
            artworkDiskHits = artworkDiskHits.get(),
            artworkNetworkLoads = artworkNetworkLoads.get(),
            artworkErrors = artworkErrors.get(),
            networkRequests = networkRequests.get(),
            networkCacheHits = networkCacheHits.get(),
            networkDeduped = networkDeduped.get(),
            networkErrors = networkErrors.get(),
            dbQueryCount = qCount,
            lastDbQueryMs = lastDbQueryMs.get(),
            avgDbQueryMs = avgQ,
            droppedFrames = droppedFrames.get(),
            totalFrames = totalFrames.get(),
            usedJavaHeapMb = usedJavaMb,
            maxJavaHeapMb = maxJavaMb,
            nativeHeapMb = nativeMb,
            availableSystemMb = availSysMb
        )
        _snapshot.value = snap
        return snap
    }

    fun resetCounters() {
        playbackBufferCount.set(0)
        lastBufferDurationMs.set(-1L)
        artworkMemHits.set(0)
        artworkDiskHits.set(0)
        artworkNetworkLoads.set(0)
        artworkErrors.set(0)
        networkRequests.set(0)
        networkCacheHits.set(0)
        networkDeduped.set(0)
        networkErrors.set(0)
        dbQueryCount.set(0)
        dbTotalQueryMs.set(0L)
        lastDbQueryMs.set(-1L)
        droppedFrames.set(0)
        totalFrames.set(0)
        captureSnapshot()
    }
}
