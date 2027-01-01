package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import coil.EventListener
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.analysis.OnDeviceAudioAnalyzer
import com.example.data.local.GalaDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.GalaPreferStore
import com.example.data.preferences.TrackOverridesStore
import com.example.data.repository.GalaRepository
import com.example.data.repository.TasteHistoryRepository
import com.example.data.scanner.MediaStoreScanner
import com.example.diagnostics.PerformanceTracker
import com.example.online.FeedCacheManager
import com.example.online.NewPipeService
import com.example.online.SavedSongsStore
import com.example.feedback.UiFeedbackManager
import com.example.playback.AudioEffectsController
import com.example.playback.GalaMediaCache
import com.example.playback.PcmVisualizerProcessor
import com.example.playback.PlaybackControllerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
class GalaApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var database: GalaDatabase
        private set
    lateinit var preferences: AppPreferencesRepository
        private set
    lateinit var trackOverrides: TrackOverridesStore
        private set
    lateinit var galaPreferStore: GalaPreferStore
        private set
    lateinit var scanner: MediaStoreScanner
        private set
    lateinit var analyzer: OnDeviceAudioAnalyzer
        private set
    lateinit var repository: GalaRepository
        private set
    lateinit var tasteHistoryRepository: TasteHistoryRepository
        private set
    lateinit var feedCacheManager: FeedCacheManager
        private set
    lateinit var visualizerProcessor: PcmVisualizerProcessor
        private set
    lateinit var effectsController: AudioEffectsController
        private set
    lateinit var playbackClient: PlaybackControllerClient
        private set
    lateinit var uiFeedback: UiFeedbackManager
        private set
    lateinit var mediaCache: GalaMediaCache
        private set
    lateinit var savedSongsStore: SavedSongsStore
        private set
    lateinit var shareMediaDownloadManager: com.example.share.ShareMediaDownloadManager
        private set

    private val _externalPlaybackActions = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val externalPlaybackActions: SharedFlow<String> = _externalPlaybackActions.asSharedFlow()

    fun emitExternalPlaybackAction(action: String) {
        _externalPlaybackActions.tryEmit(action)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(160)
            .respectCacheHeaders(false)
            .eventListener(object : EventListener {
                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    when (result.dataSource) {
                        DataSource.MEMORY_CACHE, DataSource.MEMORY -> PerformanceTracker.recordArtworkMemHit()
                        DataSource.DISK -> PerformanceTracker.recordArtworkDiskHit()
                        DataSource.NETWORK -> PerformanceTracker.recordArtworkNetworkLoad()
                    }
                }

                override fun onError(request: ImageRequest, result: ErrorResult) {
                    PerformanceTracker.recordArtworkError()
                }
            })
            .build()
    }

    suspend fun clearAllAppCaches() {
        feedCacheManager.clearAll()
        if (::mediaCache.isInitialized) mediaCache.clearAll()
        runCatching {
            val loader = coil.Coil.imageLoader(this)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
    }

    fun totalCacheSizeBytes(): Long {
        val feedBytes = if (::feedCacheManager.isInitialized) feedCacheManager.diskSizeBytes() else 0L
        val mediaBytes = if (::mediaCache.isInitialized) mediaCache.cacheSizeBytes() else 0L
        val imgBytes = runCatching {
            File(cacheDir, "image_cache").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
        return feedBytes + mediaBytes + imgBytes
    }

    override fun onCreate() {
        PerformanceTracker.markAppStart()
        super.onCreate()
        createNotificationChannel()
        database = GalaDatabase.getInstance(this)
        preferences = AppPreferencesRepository(this)
        trackOverrides = TrackOverridesStore(this)
        galaPreferStore = GalaPreferStore(this)
        scanner = MediaStoreScanner(this)
        analyzer = OnDeviceAudioAnalyzer(this)
        repository = GalaRepository(this, database.galaDao(), scanner, analyzer)
        tasteHistoryRepository = TasteHistoryRepository(database.tasteHistoryDao())
        feedCacheManager = FeedCacheManager(this)
        appScope.launch(Dispatchers.IO) {
            runCatching { NewPipeService.ensureInitialized() }
            runCatching { com.example.browser.BrowserShieldsEngine.warmUpAsync(this@GalaApplication) }
        }
        visualizerProcessor = PcmVisualizerProcessor()
        effectsController = AudioEffectsController()
        mediaCache = GalaMediaCache(this, initialMaxMb = 500)
        savedSongsStore = SavedSongsStore(this)
        shareMediaDownloadManager = com.example.share.ShareMediaDownloadManager(this)
        playbackClient = PlaybackControllerClient(this)
        uiFeedback = UiFeedbackManager(this)
        appScope.launch {
            trackOverrides.loadIfNeeded()
        }
        appScope.launch {
            galaPreferStore.loadIfNeeded()
        }
        appScope.launch {
            preferences.preferences.collect { prefs ->
                uiFeedback.updatePreferences(prefs)
                mediaCache.updateMaxSizeMb(prefs.offlineMediaCacheMaxMb)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "gala_playback",
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }
}
