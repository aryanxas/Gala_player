package com.example.playback

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.example.GalaApplication
import com.example.MainActivity
import com.example.data.local.TrackEntity
import com.example.online.NewPipeConfig
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * Full Media3 MediaLibraryService providing:
 * - Background foreground-service playback with audio focus and noisy-audio unplug handling
 * - Live PCM AudioProcessor injection for zero-permission beat-reactive visualizers
 * - Hardware Equalizer / BassBoost / Virtualizer session binding
 * - Hierarchical Wear OS / Android Auto browse tree (All Songs, Smart Moods, BPM Groups, Playlists)
 */
@UnstableApi
class GalaPlaybackService : MediaLibraryService() {

    companion object {
        const val ROOT_ID = "gala_root"
        const val NODE_ALL_TRACKS = "gala_all_tracks"
        const val NODE_SMART_MIXES = "gala_smart_mixes"
        const val NODE_BPM_GROUPS = "gala_bpm_groups"
        const val NODE_PLAYLISTS = "gala_playlists"

        const val BPM_CHILL = "bpm_chill"
        const val BPM_GROOVE = "bpm_groove"
        const val BPM_ENERGY = "bpm_energy"
        const val BPM_PEAK = "bpm_peak"

        const val CMD_TOGGLE_FAVORITE = "com.example.gala.TOGGLE_FAVORITE"
        const val CMD_CYCLE_REPEAT = "com.example.gala.CYCLE_REPEAT"
        const val EXTRA_FINGERPRINT = "fingerprint"

        const val ACTION_SYNC_EXTERNAL = "com.example.gala.ACTION_SYNC_EXTERNAL"
        const val ACTION_STOP_EXTERNAL = "com.example.gala.ACTION_STOP_EXTERNAL"
        const val ACTION_EXT_TOGGLE_PLAY = "com.example.gala.ACTION_EXT_TOGGLE_PLAY"
        const val ACTION_EXT_PAUSE = "com.example.gala.ACTION_EXT_PAUSE"
        const val ACTION_EXT_PLAY = "com.example.gala.ACTION_EXT_PLAY"
        const val ACTION_EXT_NEXT = "com.example.gala.ACTION_EXT_NEXT"
        const val ACTION_EXT_PREV = "com.example.gala.ACTION_EXT_PREV"
        const val ACTION_EXT_SEEK_FORWARD_10S = "com.example.gala.ACTION_EXT_SEEK_FORWARD_10S"
        const val ACTION_EXT_SEEK_BACK_10S = "com.example.gala.ACTION_EXT_SEEK_BACK_10S"
        const val EXTRA_EXT_TITLE = "ext_title"
        const val EXTRA_EXT_ARTIST = "ext_artist"
        const val EXTRA_EXT_PLAYING = "ext_playing"
        const val EXTRA_EXT_ARTWORK_URL = "ext_artwork_url"
        const val EXTRA_SEPARATE_AUDIO_URL = "gala_separate_audio_url"
        const val EXTRA_SEPARATE_AUDIO_MIME = "gala_separate_audio_mime"
        private const val EXTERNAL_NOTIF_CHANNEL_ID = "gala_playback"
        private const val EXTERNAL_NOTIF_ID = 4107
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var externalMediaSession: MediaSession? = null
    private var externalSessionPlayer: ExternalYtSessionPlayer? = null
    private lateinit var player: ExoPlayer
    private var externalPlaybackActive: Boolean = false
    private var extTitle: String = "Playing online"
    private var extArtist: String = "YT Music"
    private var extIsPlaying: Boolean = false
    private var extArtworkBytes: ByteArray? = null
    private var externalWakeLock: PowerManager.WakeLock? = null
    private var externalWifiLock: WifiManager.WifiLock? = null
    private var lastExtArtworkUrl: String = ""
    private var lastExtArtworkBitmap: android.graphics.Bitmap? = null
    @Volatile
    private var earbudConfig: EarbudControlsConfig = EarbudControlsConfig()
    private val earbudTapHandler = Handler(Looper.getMainLooper())
    private val earbudTapTracker = EarbudTapTracker()
    private val earbudTapFlushRunnable = Runnable {
        val count = earbudTapTracker.consumeCount()
        if (count > 0) {
            dispatchEarbudAction(earbudConfig.actionForTapCount(count))
        }
    }

    private inner class ExternalYtSessionPlayer(
        looper: android.os.Looper
    ) : SimpleBasePlayer(looper) {
        fun notifyExternalStateChanged() {
            invalidateState()
        }

        override fun getState(): State {
            val commands = Player.Commands.Builder()
                .add(Player.COMMAND_PLAY_PAUSE)
                .add(Player.COMMAND_STOP)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_GET_METADATA)
                .add(Player.COMMAND_GET_TIMELINE)
                .build()
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(extTitle)
                .setArtist(extArtist)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setIsPlayable(true)
            val artBytes = extArtworkBytes
            if (artBytes != null && artBytes.isNotEmpty()) {
                metaBuilder.setArtworkData(artBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            } else if (lastExtArtworkUrl.isNotBlank()) {
                metaBuilder.setArtworkUri(Uri.parse(lastExtArtworkUrl))
            }
            val itemData = MediaItemData.Builder("ext_yt_current")
                .setMediaMetadata(metaBuilder.build())
                .setIsSeekable(false)
                .setIsDynamic(true)
                .build()
            return State.Builder()
                .setAvailableCommands(commands)
                .setPlayWhenReady(extIsPlaying, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(if (externalPlaybackActive) Player.STATE_READY else Player.STATE_IDLE)
                .setPlaylist(listOf(itemData))
                .setCurrentMediaItemIndex(0)
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            extIsPlaying = playWhenReady
            updateExternalLocks(active = playWhenReady)
            app.emitExternalPlaybackAction(if (playWhenReady) ACTION_EXT_PLAY else ACTION_EXT_PAUSE)
            refreshExternalNotification()
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            extIsPlaying = false
            updateExternalLocks(active = false)
            app.emitExternalPlaybackAction(ACTION_EXT_PAUSE)
            refreshExternalNotification()
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int
        ): ListenableFuture<*> {
            when (seekCommand) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> app.emitExternalPlaybackAction(ACTION_EXT_NEXT)
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> app.emitExternalPlaybackAction(ACTION_EXT_PREV)
            }
            return Futures.immediateVoidFuture()
        }
    }

    private fun ensureExternalMediaSession(): MediaSession {
        externalMediaSession?.let { return it }
        val extPlayer = ExternalYtSessionPlayer(mainLooper)
        externalSessionPlayer = extPlayer
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return MediaSession.Builder(this, extPlayer)
            .setId("gala_external_yt")
            .setSessionActivity(openAppIntent)
            .setCallback(externalSessionCallback)
            .build()
            .also { externalMediaSession = it }
    }

    private val externalSessionCallback = object : MediaSession.Callback {
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            return handleMediaButtonEvent(intent)
        }
    }

    private fun isCurrentOnlineItem(): Boolean {
        if (externalPlaybackActive) return true
        if (!::player.isInitialized) return false
        val id = player.currentMediaItem?.mediaId ?: return false
        return id.startsWith("online:") || id.startsWith("yt:")
    }

    private fun dispatchEarbudAction(action: EarbudTapAction) {
        val isOnline = isCurrentOnlineItem()
        when (action) {
            EarbudTapAction.NONE -> Unit
            EarbudTapAction.PLAY_PAUSE -> {
                if (externalPlaybackActive) {
                    val nextPlaying = !extIsPlaying
                    extIsPlaying = nextPlaying
                    updateExternalLocks(active = nextPlaying)
                    refreshExternalNotification()
                    app.emitExternalPlaybackAction(if (nextPlaying) ACTION_EXT_PLAY else ACTION_EXT_PAUSE)
                } else if (::player.isInitialized) {
                    if (player.isPlaying) player.pause() else player.play()
                }
            }
            EarbudTapAction.PAUSE_STOP -> {
                if (externalPlaybackActive) {
                    extIsPlaying = false
                    updateExternalLocks(active = false)
                    refreshExternalNotification()
                    app.emitExternalPlaybackAction(ACTION_EXT_PAUSE)
                } else if (::player.isInitialized) {
                    player.pause()
                }
            }
            EarbudTapAction.NEXT -> {
                if (isOnline) {
                    app.emitExternalPlaybackAction(ACTION_EXT_NEXT)
                } else if (::player.isInitialized) {
                    player.seekToNextMediaItem()
                }
            }
            EarbudTapAction.PREVIOUS -> {
                if (isOnline) {
                    if (!externalPlaybackActive && ::player.isInitialized && player.currentPosition > 3_000L) {
                        player.seekTo(0L)
                    } else {
                        app.emitExternalPlaybackAction(ACTION_EXT_PREV)
                    }
                } else if (::player.isInitialized) {
                    if (player.currentPosition > 3_000L) player.seekTo(0L)
                    else player.seekToPreviousMediaItem()
                }
            }
            EarbudTapAction.SEEK_FORWARD_10S -> {
                if (externalPlaybackActive) {
                    app.emitExternalPlaybackAction(ACTION_EXT_SEEK_FORWARD_10S)
                } else if (::player.isInitialized) {
                    val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                    player.seekTo((player.currentPosition + 10_000L).coerceAtMost(dur))
                }
            }
            EarbudTapAction.SEEK_BACK_10S -> {
                if (externalPlaybackActive) {
                    app.emitExternalPlaybackAction(ACTION_EXT_SEEK_BACK_10S)
                } else if (::player.isInitialized) {
                    player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                }
            }
        }
    }

    private fun handleMediaButtonEvent(intent: Intent): Boolean {
        val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        } ?: return false

        // Ignore ACTION_UP / repeats so every physical tap triggers exactly once
        if (keyEvent.action != KeyEvent.ACTION_DOWN || keyEvent.repeatCount > 0) {
            return keyEvent.keyCode in setOf(
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.KEYCODE_MEDIA_STOP,
                KeyEvent.KEYCODE_MEDIA_NEXT,
                KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                KeyEvent.KEYCODE_MEDIA_REWIND
            )
        }

        return when (keyEvent.keyCode) {
            KeyEvent.KEYCODE_HEADSETHOOK -> {
                val count = earbudTapTracker.recordTap(SystemClock.elapsedRealtime())
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                if (count >= 3) {
                    earbudTapTracker.consumeCount()
                    dispatchEarbudAction(earbudConfig.actionForTapCount(3))
                } else {
                    earbudTapHandler.postDelayed(earbudTapFlushRunnable, earbudConfig.multiTapWindowMs)
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                // Some Bluetooth earbuds emit repeated PLAY_PAUSE for double/triple tap
                val count = earbudTapTracker.recordTap(SystemClock.elapsedRealtime())
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                if (count >= 3) {
                    earbudTapTracker.consumeCount()
                    dispatchEarbudAction(earbudConfig.actionForTapCount(3))
                } else {
                    earbudTapHandler.postDelayed(earbudTapFlushRunnable, earbudConfig.multiTapWindowMs)
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                earbudTapTracker.reset()
                if (externalPlaybackActive) {
                    extIsPlaying = true
                    updateExternalLocks(active = true)
                    refreshExternalNotification()
                    app.emitExternalPlaybackAction(ACTION_EXT_PLAY)
                } else if (::player.isInitialized) {
                    if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
                    player.play()
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                earbudTapTracker.reset()
                dispatchEarbudAction(EarbudTapAction.PAUSE_STOP)
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                earbudTapTracker.reset()
                dispatchEarbudAction(EarbudTapAction.NEXT)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                earbudTapTracker.reset()
                dispatchEarbudAction(EarbudTapAction.PREVIOUS)
                true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                earbudTapTracker.reset()
                dispatchEarbudAction(EarbudTapAction.SEEK_FORWARD_10S)
                true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
                earbudTapTracker.reset()
                dispatchEarbudAction(EarbudTapAction.SEEK_BACK_10S)
                true
            }
            else -> false
        }
    }

    private fun releaseExternalMediaSession() {
        externalMediaSession?.release()
        externalMediaSession = null
        externalSessionPlayer = null
    }

    private fun refreshExternalNotification() {
        if (!externalPlaybackActive) return
        externalSessionPlayer?.notifyExternalStateChanged()
        val cachedArt = if (lastExtArtworkUrl.isNotBlank()) lastExtArtworkBitmap else null
        val updatedNotif = buildExternalNotification(extTitle, extArtist, extIsPlaying, cachedArt)
        runCatching {
            getSystemService(NotificationManager::class.java)?.notify(EXTERNAL_NOTIF_ID, updatedNotif)
        }
    }

    private val app: GalaApplication get() = application as GalaApplication

    override fun onCreate() {
        super.onCreate()
        val pcmProcessor = app.visualizerProcessor
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(pcmProcessor))
                    .build()
            }
        }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_200
            )
            .setBackBuffer(
                /* backBufferDurationMs = */ 10_000,
                /* retainBackBufferFromKeyframe = */ true
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(NewPipeConfig.DEFAULT_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
        val upstreamDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val dataSourceFactory = app.mediaCache.wrapDataSourceFactory(upstreamDataSourceFactory)
        val extractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val retryPolicy = androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(
            /* minimumLoadableRetryCount = */ 5
        )
        val baseMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(retryPolicy)
        // Wraps DefaultMediaSourceFactory so adaptive dual-stream items (independent 720p video
        // + highest-quality audio) play synchronously via MergingMediaSource with zero transcoding
        // while all local music and single-stream items pass straight through unchanged.
        val mediaSourceFactory = object : MediaSource.Factory {
            override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
                baseMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
                baseMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }

            override fun getSupportedTypes(): IntArray = baseMediaSourceFactory.supportedTypes

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val extras = mediaItem.mediaMetadata.extras
                val sepAudioUrl = extras?.getString(EXTRA_SEPARATE_AUDIO_URL).orEmpty().trim()
                if (sepAudioUrl.isBlank()) {
                    return baseMediaSourceFactory.createMediaSource(mediaItem)
                }
                val sepAudioMime = extras?.getString(EXTRA_SEPARATE_AUDIO_MIME)?.trim()?.lowercase().orEmpty()
                val videoItem = mediaItem.buildUpon()
                    .setMediaMetadata(
                        mediaItem.mediaMetadata.buildUpon()
                            .setExtras(Bundle.EMPTY)
                            .build()
                    )
                    .build()
                val audioItemBuilder = MediaItem.Builder()
                    .setMediaId("${mediaItem.mediaId}:audio")
                    .setUri(Uri.parse(sepAudioUrl))
                // Only pass genuine container MIME types; never raw codec strings like "mp4a.40.2"
                val validContainerMime = when {
                    sepAudioMime == "application/x-mpegurl" || sepAudioUrl.contains(".m3u8", ignoreCase = true) ->
                        androidx.media3.common.MimeTypes.APPLICATION_M3U8
                    sepAudioMime in setOf(
                        "audio/mp4",
                        "audio/mpeg",
                        "audio/flac",
                        "audio/ogg",
                        "audio/webm",
                        "audio/wav",
                        "audio/x-wav"
                    ) -> sepAudioMime
                    else -> null
                }
                if (validContainerMime != null) {
                    audioItemBuilder.setMimeType(validContainerMime)
                }
                val videoSource = baseMediaSourceFactory.createMediaSource(videoItem)
                val audioSource = baseMediaSourceFactory.createMediaSource(audioItemBuilder.build())
                return MergingMediaSource(
                    /* adjustPeriodTimeOffsets = */ true,
                    /* clipDurations = */ false,
                    videoSource,
                    audioSource
                )
            }
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setPauseAtEndOfMediaItems(false)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (player.isPlaying) {
                    app.effectsController.attachToSession(audioSessionId)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val scheme = mediaItem?.localConfiguration?.uri?.scheme?.lowercase()
                val isHttp = scheme == "http" || scheme == "https"
                val desiredWakeMode = if (isHttp) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL
                player.setWakeMode(desiredWakeMode)
                if (isHttp && player.playWhenReady) {
                    updateExternalLocks(active = true)
                }
                val fp = mediaItem?.mediaId ?: return
                if (fp.startsWith("online:") || fp.startsWith("yt:")) return
                serviceScope.launch(Dispatchers.IO) {
                    app.repository.recordPlay(fp)
                    app.preferences.setLastPlayedFingerprint(fp)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val mediaId = player.currentMediaItem?.mediaId
                val isOnline = mediaId != null && (mediaId.startsWith("online:") || mediaId.startsWith("yt:"))
                if (playbackState == Player.STATE_ENDED && isOnline) {
                    // Hold CPU/Wi-Fi lock briefly across the async gap while GalaApp resolves the next song
                    updateExternalLocks(active = true)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val scheme = player.currentMediaItem?.localConfiguration?.uri?.scheme?.lowercase()
                val isHttp = scheme == "http" || scheme == "https"
                val mediaId = player.currentMediaItem?.mediaId
                val isOnline = mediaId != null && (mediaId.startsWith("online:") || mediaId.startsWith("yt:"))
                if (isPlaying) {
                    if (isHttp) updateExternalLocks(active = true)
                    if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                        app.effectsController.attachToSession(player.audioSessionId)
                    }
                } else {
                    if (!externalPlaybackActive && !isHttp && !(isOnline && player.playbackState == Player.STATE_ENDED)) {
                        updateExternalLocks(active = false)
                    }
                    app.visualizerProcessor.decayToSilence()
                }
            }
        })

        // Restore persisted EQ preset once attached
        serviceScope.launch(Dispatchers.IO) {
            val prefs = app.preferences.getOnce()
            app.visualizerProcessor.sensitivity = prefs.visualizerSensitivity
            app.visualizerProcessor.bounce = prefs.visualizerBounce
            app.visualizerProcessor.damping = prefs.visualizerDamping
            val safeSpeed = prefs.playbackSpeed.coerceIn(0.60f, 1.40f)
            serviceScope.launch(Dispatchers.Main.immediate) {
                player.playbackParameters = PlaybackParameters(safeSpeed, safeSpeed)
            }
            val presets = app.repository.allEqPresets.first()
            val active = presets.firstOrNull { it.id == prefs.activeEqPresetId } ?: presets.firstOrNull()
            if (active != null) {
                app.effectsController.applyPreset(active, prefs.eqEnabled)
            }
        }
        serviceScope.launch {
            app.preferences.preferences.collect { prefs ->
                earbudConfig = EarbudControlsConfig(
                    singleTap = prefs.earbudSingleTapAction,
                    doubleTap = prefs.earbudDoubleTapAction,
                    tripleTap = prefs.earbudTripleTapAction
                )
            }
        }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val customButtons = ImmutableList.of(
            CommandButton.Builder(CommandButton.ICON_HEART_UNFILLED)
                .setDisplayName("Favorite")
                .setSessionCommand(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
                .build(),
            CommandButton.Builder(CommandButton.ICON_REPEAT_ALL)
                .setDisplayName("Repeat")
                .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                .build()
        )

        val sessionPlayer = object : ForwardingPlayer(player) {
            private fun isCurrentOnline(): Boolean {
                val id = currentMediaItem?.mediaId ?: return false
                return id.startsWith("online:") || id.startsWith("yt:")
            }

            override fun getAvailableCommands(): Player.Commands {
                val base = super.getAvailableCommands()
                return if (isCurrentOnline() || externalPlaybackActive) {
                    base.buildUpon()
                        .add(Player.COMMAND_PLAY_PAUSE)
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .build()
                } else {
                    base
                }
            }

            override fun isCommandAvailable(command: Int): Boolean {
                if ((isCurrentOnline() || externalPlaybackActive) && command in setOf(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_PREVIOUS,
                        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                    )
                ) {
                    return true
                }
                return super.isCommandAvailable(command)
            }

            override fun seekToNext() {
                if (isCurrentOnline()) {
                    app.emitExternalPlaybackAction(ACTION_EXT_NEXT)
                } else {
                    super.seekToNext()
                }
            }

            override fun seekToNextMediaItem() {
                if (isCurrentOnline()) {
                    app.emitExternalPlaybackAction(ACTION_EXT_NEXT)
                } else {
                    super.seekToNextMediaItem()
                }
            }

            override fun seekToPrevious() {
                if (isCurrentOnline()) {
                    if (currentPosition > 3_000L) super.seekTo(0L)
                    else app.emitExternalPlaybackAction(ACTION_EXT_PREV)
                } else {
                    super.seekToPrevious()
                }
            }

            override fun seekToPreviousMediaItem() {
                if (isCurrentOnline()) {
                    if (currentPosition > 3_000L) super.seekTo(0L)
                    else app.emitExternalPlaybackAction(ACTION_EXT_PREV)
                } else {
                    super.seekToPreviousMediaItem()
                }
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, sessionPlayer, libraryCallback)
            .setSessionActivity(sessionActivityIntent)
            .setCustomLayout(customButtons)
            .build()
    }

    private fun isTrustedMediaController(session: MediaSession, controller: MediaSession.ControllerInfo): Boolean {
        val pkg = controller.packageName
        return pkg == packageName ||
            controller.uid == android.os.Process.myUid() ||
            controller.uid == android.os.Process.SYSTEM_UID ||
            pkg == "com.android.systemui" ||
            pkg == "com.android.bluetooth" ||
            pkg == "com.google.android.projection.gearhead" ||
            pkg == "com.google.android.wearable.app" ||
            pkg.startsWith("com.google.android.media") ||
            session.isMediaNotificationController(controller) ||
            session.isAutoCompanionController(controller) ||
            session.isAutomotiveController(controller)
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            if (!isTrustedMediaController(session, controller)) {
                // Allow standard playback transport controls for launchers/widgets (e.g., Niagara Launcher)
                // while withholding library browsing and custom commands from untrusted callers.
                val transportCommands = Player.Commands.Builder()
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_PREPARE)
                    .add(Player.COMMAND_STOP)
                    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_GET_METADATA)
                    .add(Player.COMMAND_GET_TIMELINE)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailablePlayerCommands(transportCommands)
                    .setAvailableSessionCommands(androidx.media3.session.SessionCommands.EMPTY)
                    .build()
            }
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            return handleMediaButtonEvent(intent)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_TOGGLE_FAVORITE -> {
                    val fp = args.getString(EXTRA_FINGERPRINT) ?: player.currentMediaItem?.mediaId
                    if (!fp.isNullOrBlank()) {
                        serviceScope.launch(Dispatchers.IO) {
                            val tracks = app.repository.allTracks.first()
                            val target = tracks.firstOrNull { it.fingerprint == fp }
                            if (target != null) {
                                app.repository.setFavorite(fp, !target.isFavorite)
                            }
                        }
                    }
                }
                CMD_CYCLE_REPEAT -> {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableItem(ROOT_ID, "Gala Player", "Your offline music library", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future(Dispatchers.IO) {
            val allItems = when (parentId) {
                ROOT_ID -> listOf(
                    browsableItem(NODE_ALL_TRACKS, "All Songs", "Play your local library", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                    browsableItem(NODE_SMART_MIXES, "Smart Moods", "On-device BPM & energy mixes", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                    browsableItem(NODE_BPM_GROUPS, "BPM Groups", "Tempo-sorted collections", MediaMetadata.MEDIA_TYPE_FOLDER_GENRES),
                    browsableItem(NODE_PLAYLISTS, "Playlists", "Your custom playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                )
                NODE_ALL_TRACKS -> visibleTracks().map { it.toMediaItem() }
                NODE_SMART_MIXES -> app.repository.builtInSmartMixes.map { mix ->
                    browsableItem("smart:${mix.id}", mix.title, mix.subtitle, MediaMetadata.MEDIA_TYPE_PLAYLIST)
                }
                NODE_BPM_GROUPS -> listOf(
                    browsableItem(BPM_CHILL, "Slow & Chill (< 95 BPM)", "Calm listening", MediaMetadata.MEDIA_TYPE_GENRE),
                    browsableItem(BPM_GROOVE, "Groove (95–120 BPM)", "Steady flow", MediaMetadata.MEDIA_TYPE_GENRE),
                    browsableItem(BPM_ENERGY, "Energy (120–145 BPM)", "Upbeat motion", MediaMetadata.MEDIA_TYPE_GENRE),
                    browsableItem(BPM_PEAK, "Peak (145+ BPM)", "High tempo", MediaMetadata.MEDIA_TYPE_GENRE)
                )
                NODE_PLAYLISTS -> app.repository.allPlaylists.first().map { pl ->
                    browsableItem("pl:${pl.id}", pl.name, pl.description.ifBlank { if (pl.isSmart) "Smart Mix" else "Playlist" }, MediaMetadata.MEDIA_TYPE_PLAYLIST)
                }
                BPM_CHILL -> visibleTracks().filter { (it.bpm ?: 0) in 1..94 }.map { it.toMediaItem() }
                BPM_GROOVE -> visibleTracks().filter { (it.bpm ?: 0) in 95..120 }.map { it.toMediaItem() }
                BPM_ENERGY -> visibleTracks().filter { (it.bpm ?: 0) in 121..145 }.map { it.toMediaItem() }
                BPM_PEAK -> visibleTracks().filter { (it.bpm ?: 0) >= 146 }.map { it.toMediaItem() }
                else -> resolveCollectionChildren(parentId)
            }
            val safePage = page.coerceAtLeast(0)
            val safePageSize = if (pageSize <= 0) 50 else pageSize.coerceAtMost(100)
            val fromIdx = (safePage.toLong() * safePageSize.toLong()).coerceAtMost(allItems.size.toLong()).toInt()
            val toIdx = (fromIdx + safePageSize).coerceAtMost(allItems.size)
            val paged = if (fromIdx < toIdx) allItems.subList(fromIdx, toIdx) else emptyList()
            LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future(Dispatchers.IO) {
            val track = visibleTracks().firstOrNull { it.fingerprint == mediaId }
            if (track != null) LibraryResult.ofItem(track.toMediaItem(), null)
            else LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = serviceScope.future(Dispatchers.IO) {
            val byFp = visibleTracks().associateBy { it.fingerprint }
            mediaItems.map { item ->
                byFp[item.mediaId]?.toMediaItem() ?: item
            }.toMutableList()
        }
    }

    private suspend fun visibleTracks(): List<TrackEntity> {
        val hidden = app.preferences.getOnce().hiddenTrackFingerprints
        val tracks = app.repository.allTracks.first()
        return if (hidden.isEmpty()) tracks else tracks.filterNot { it.fingerprint in hidden }
    }

    private suspend fun resolveCollectionChildren(parentId: String): List<MediaItem> {
        val tracks = visibleTracks()
        return when {
            parentId.startsWith("smart:") -> {
                val mixId = parentId.removePrefix("smart:")
                val mix = app.repository.builtInSmartMixes.firstOrNull { it.id == mixId } ?: return emptyList()
                val matched = when {
                    mix.isSpecialFavorites -> tracks.filter { it.isFavorite }
                    mix.isSpecialMostPlayed -> tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
                    mix.isSpecialRecent -> tracks.sortedByDescending { it.dateAddedMs }.take(40)
                    else -> app.repository.filterSmartTracks(tracks, mix.rule)
                }
                matched.map { it.toMediaItem() }
            }
            parentId.startsWith("pl:") -> {
                val plId = parentId.removePrefix("pl:")
                val playlist = app.repository.allPlaylists.first().firstOrNull { it.id == plId } ?: return emptyList()
                if (playlist.isSmart) {
                    app.repository.filterSmartTracks(tracks, playlist.toRule()).map { it.toMediaItem() }
                } else {
                    val refs = app.repository.allPlaylistCrossRefs.first()
                        .filter { it.playlistId == plId }
                        .sortedBy { it.position }
                    val byFp = tracks.associateBy { it.fingerprint }
                    refs.mapNotNull { byFp[it.trackFingerprint]?.toMediaItem() }
                }
            }
            else -> emptyList()
        }
    }

    private fun browsableItem(id: String, title: String, subtitle: String, mediaType: Int): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC_EXTERNAL -> {
                val title = intent.getStringExtra(EXTRA_EXT_TITLE).orEmpty().ifBlank { "Playing online" }
                val artist = intent.getStringExtra(EXTRA_EXT_ARTIST).orEmpty().ifBlank { "YT Music" }
                val artworkUrl = com.example.online.OnlineArtworkUtils.upgradeArtworkUrl(
                    intent.getStringExtra(EXTRA_EXT_ARTWORK_URL).orEmpty().trim(),
                    targetSizePx = 512
                )
                val isPlaying = intent.getBooleanExtra(EXTRA_EXT_PLAYING, true)
                externalPlaybackActive = true
                extTitle = title
                extArtist = artist
                extIsPlaying = isPlaying
                if (artworkUrl != lastExtArtworkUrl) {
                    extArtworkBytes = null
                    lastExtArtworkBitmap = null
                }
                ensureExternalMediaSession()
                externalSessionPlayer?.notifyExternalStateChanged()
                updateExternalLocks(active = isPlaying)
                val cachedArt = if (artworkUrl.isNotBlank() && artworkUrl == lastExtArtworkUrl) lastExtArtworkBitmap else null
                val notification = buildExternalNotification(title, artist, isPlaying, cachedArt)
                runCatching {
                    val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    } else {
                        0
                    }
                    ServiceCompat.startForeground(this, EXTERNAL_NOTIF_ID, notification, fgType)
                }
                if (artworkUrl.isNotBlank() && artworkUrl != lastExtArtworkUrl) {
                    lastExtArtworkUrl = artworkUrl
                    serviceScope.launch(Dispatchers.IO) {
                        val bmp = runCatching {
                            val req = coil.request.ImageRequest.Builder(this@GalaPlaybackService)
                                .data(artworkUrl)
                                .size(512, 512)
                                .allowHardware(false)
                                .build()
                            val res = coil.Coil.imageLoader(this@GalaPlaybackService).execute(req)
                            (res.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        }.getOrNull()
                        if (bmp != null && artworkUrl == lastExtArtworkUrl && externalPlaybackActive) {
                            val pngBytes = runCatching {
                                java.io.ByteArrayOutputStream().use { out ->
                                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
                                    out.toByteArray()
                                }
                            }.getOrNull()
                            lastExtArtworkBitmap = bmp
                            extArtworkBytes = pngBytes
                            serviceScope.launch(Dispatchers.Main.immediate) {
                                refreshExternalNotification()
                            }
                        }
                    }
                }
                return START_STICKY
            }
            ACTION_STOP_EXTERNAL -> {
                externalPlaybackActive = false
                extIsPlaying = false
                releaseExternalMediaSession()
                updateExternalLocks(active = false)
                runCatching {
                    if (!::player.isInitialized || !player.isPlaying) {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    } else {
                        getSystemService(NotificationManager::class.java)?.cancel(EXTERNAL_NOTIF_ID)
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_EXT_TOGGLE_PLAY -> {
                if (externalPlaybackActive) {
                    val nextPlaying = !extIsPlaying
                    extIsPlaying = nextPlaying
                    updateExternalLocks(active = nextPlaying)
                    refreshExternalNotification()
                    app.emitExternalPlaybackAction(if (nextPlaying) ACTION_EXT_PLAY else ACTION_EXT_PAUSE)
                } else if (::player.isInitialized) {
                    if (player.isPlaying) player.pause() else player.play()
                }
                return START_STICKY
            }
            ACTION_EXT_PAUSE -> {
                extIsPlaying = false
                if (!externalPlaybackActive && ::player.isInitialized) {
                    player.pause()
                }
                updateExternalLocks(active = false)
                refreshExternalNotification()
                app.emitExternalPlaybackAction(ACTION_EXT_PAUSE)
                return START_STICKY
            }
            ACTION_EXT_PLAY -> {
                extIsPlaying = true
                if (!externalPlaybackActive && ::player.isInitialized) {
                    if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
                    player.play()
                }
                updateExternalLocks(active = true)
                refreshExternalNotification()
                app.emitExternalPlaybackAction(ACTION_EXT_PLAY)
                return START_STICKY
            }
            ACTION_EXT_NEXT,
            ACTION_EXT_PREV -> {
                intent.action?.let { app.emitExternalPlaybackAction(it) }
                return START_STICKY
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun updateExternalLocks(active: Boolean) {
        if (active) {
            if (externalWakeLock?.isHeld != true) {
                externalWakeLock = runCatching {
                    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GalaPlayer:YtServiceWake")?.apply {
                        setReferenceCounted(false)
                        acquire(4L * 60L * 60L * 1000L)
                    }
                }.getOrNull()
            }
            if (externalWifiLock?.isHeld != true) {
                externalWifiLock = runCatching {
                    val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    @Suppress("DEPRECATION")
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    } else {
                        WifiManager.WIFI_MODE_FULL_HIGH_PERF
                    }
                    wm?.createWifiLock(mode, "GalaPlayer:YtServiceWifi")?.apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                }.getOrNull()
            }
        } else {
            runCatching { if (externalWakeLock?.isHeld == true) externalWakeLock?.release() }
            externalWakeLock = null
            runCatching { if (externalWifiLock?.isHeld == true) externalWifiLock?.release() }
            externalWifiLock = null
        }
    }

    private fun buildExternalNotification(
        title: String,
        artist: String,
        isPlaying: Boolean,
        artwork: android.graphics.Bitmap? = null
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun actionPending(code: Int, action: String): PendingIntent = PendingIntent.getService(
            this,
            code,
            Intent(this, GalaPlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val toggleLabel = if (isPlaying) "Pause" else "Play"
        val builder = NotificationCompat.Builder(this, EXTERNAL_NOTIF_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText("Gala Player")
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setColorized(artwork != null)
            .addAction(android.R.drawable.ic_media_previous, "Previous", actionPending(11, ACTION_EXT_PREV))
            .addAction(toggleIcon, toggleLabel, actionPending(12, ACTION_EXT_TOGGLE_PLAY))
            .addAction(android.R.drawable.ic_media_next, "Next", actionPending(13, ACTION_EXT_NEXT))
        if (artwork != null) {
            builder.setLargeIcon(artwork)
        }
        val extSession = ensureExternalMediaSession()
        runCatching {
            builder.setStyle(
                androidx.media3.session.MediaStyleNotificationHelper.MediaStyle(extSession)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        }
        return builder.build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Stop playback completely when the user closes Gala Player from Recents.
        externalPlaybackActive = false
        extIsPlaying = false
        app.emitExternalPlaybackAction(ACTION_EXT_PAUSE)
        if (::player.isInitialized) {
            runCatching {
                player.playWhenReady = false
                player.stop()
                player.clearMediaItems()
            }
        }
        releaseExternalMediaSession()
        updateExternalLocks(active = false)
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(EXTERNAL_NOTIF_ID)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        externalPlaybackActive = false
        releaseExternalMediaSession()
        updateExternalLocks(active = false)
        app.effectsController.release()
        app.visualizerProcessor.decayToSilence()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        earbudTapHandler.removeCallbacks(earbudTapFlushRunnable)
        earbudTapTracker.reset()
        serviceScope.cancel()
        super.onDestroy()
    }
}

fun TrackEntity.toMediaItem(): MediaItem {
    val artUri = if (albumId > 0L) {
        Uri.parse("content://media/external/audio/albumart/$albumId")
    } else null
    val extras = Bundle().apply {
        putString("format", formatBadge)
        bpm?.let { putInt("bpm", it) }
        energy?.let { putFloat("energy", it) }
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setArtworkUri(artUri)
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(fingerprint)
        .setUri(Uri.parse(contentUri))
        .setMediaMetadata(metadata)
        .build()
}
