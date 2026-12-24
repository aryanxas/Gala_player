package com.example.browser

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single, process-wide guard around [YoutubeDL.getInstance().init] so the bundled
 * native runtime is extracted exactly once, no matter which feature (downloads,
 * format sniffing, or the playback stream extractor) touches it first.
 *
 * youtubedl-android's init is relatively expensive (unpacks the Python runtime),
 * so we memoize the result, run it on [Dispatchers.IO], and optionally pre-warm
 * it on app idle.
 */
object YoutubeDlInitializer {
    private val mutex = Mutex()
    private val preWarmScheduled = AtomicBoolean(false)

    @Volatile
    private var initialized = false

    suspend fun ensureInitialized(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        if (initialized) return@withContext Result.success(Unit)
        mutex.withLock {
            if (initialized) return@withLock Result.success(Unit)
            runCatching {
                YoutubeDL.getInstance().init(context.applicationContext)
                initialized = true
            }
        }
    }

    /**
     * Unpacks the bundled Python/yt-dlp runtime in the background after app startup
     * settles so the first song tap does not pay the cold initialization cost.
     */
    fun preWarmOnIdle(
        context: Context,
        scope: CoroutineScope,
        delayMs: Long = 2_500L
    ) {
        if (initialized) return
        if (!preWarmScheduled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            delay(delayMs)
            ensureInitialized(appContext)
        }
    }

    fun isInitialized(): Boolean = initialized
}
