package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.data.analysis.OnDeviceAudioAnalyzer
import com.example.data.local.GalaDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.GalaPreferStore
import com.example.data.preferences.TrackOverridesStore
import com.example.data.repository.GalaRepository
import com.example.data.scanner.MediaStoreScanner
import com.example.online.NewPipeService
import com.example.feedback.UiFeedbackManager
import com.example.playback.AudioEffectsController
import com.example.playback.PcmVisualizerProcessor
import com.example.playback.PlaybackControllerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class GalaApplication : Application() {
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
    lateinit var visualizerProcessor: PcmVisualizerProcessor
        private set
    lateinit var effectsController: AudioEffectsController
        private set
    lateinit var playbackClient: PlaybackControllerClient
        private set
    lateinit var uiFeedback: UiFeedbackManager
        private set

    private val _externalPlaybackActions = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val externalPlaybackActions: SharedFlow<String> = _externalPlaybackActions.asSharedFlow()

    fun emitExternalPlaybackAction(action: String) {
        _externalPlaybackActions.tryEmit(action)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        database = GalaDatabase.getInstance(this)
        preferences = AppPreferencesRepository(this)
        trackOverrides = TrackOverridesStore(this)
        galaPreferStore = GalaPreferStore(this)
        scanner = MediaStoreScanner(this)
        analyzer = OnDeviceAudioAnalyzer(this)
        repository = GalaRepository(this, database.galaDao(), scanner, analyzer)
        appScope.launch(Dispatchers.IO) {
            runCatching { NewPipeService.ensureInitialized() }
        }
        visualizerProcessor = PcmVisualizerProcessor()
        effectsController = AudioEffectsController()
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
