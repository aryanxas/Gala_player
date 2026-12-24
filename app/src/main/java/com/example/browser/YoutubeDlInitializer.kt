package com.example.browser

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single, process-wide guard around [YoutubeDL.getInstance().init] so the bundled
 * native runtime is extracted exactly once, no matter which feature (downloads,
 * format sniffing, or the new playback stream extractor) touches it first.
 *
 * youtubedl-android's init is relatively expensive (unpacks the Python runtime),
 * so we memoize the result and return early on subsequent calls.
 */
object YoutubeDlInitializer {
    private val mutex = Mutex()
    @Volatile
    private var initialized = false

    suspend fun ensureInitialized(context: Context): Result<Unit> = mutex.withLock {
        if (initialized) return@withLock Result.success(Unit)
        runCatching {
            YoutubeDL.getInstance().init(context.applicationContext)
            initialized = true
        }
    }

    fun isInitialized(): Boolean = initialized
}
