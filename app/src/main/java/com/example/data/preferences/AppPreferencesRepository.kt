package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AtmosphereMode
import com.example.model.RepeatModeState
import com.example.model.SortOption
import com.example.model.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.galaDataStore: DataStore<Preferences> by preferencesDataStore(name = "gala_preferences")

data class GalaPreferences(
    val atmosphereMode: AtmosphereMode = AtmosphereMode.VELVET,
    val dynamicArtEnabled: Boolean = true,
    val offlineMode: Boolean = false,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.HALO,
    val visualizerSensitivity: Float = 1.25f,
    val visualizerBounce: Float = 1.15f,
    val visualizerDamping: Float = 0.62f,
    val visualizerGlow: Float = 1.0f,
    val eqEnabled: Boolean = true,
    val activeEqPresetId: String = "builtin_cozy",
    val playbackSpeed: Float = 1.0f,
    val sortOption: SortOption = SortOption.BPM_ASC,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.ALL,
    val lastPlayedFingerprint: String = "",
    val autoBackupEnabled: Boolean = false,
    val lastDriveBackupMs: Long = 0L,
    val driveAccountEmail: String = "",
    val driveBackupFileId: String = "",
    val scanFoldersCsv: String = "",
    val bundledMusicSeeded: Boolean = false,
    val browserDarkModeEnabled: Boolean = true,
    val browserDesktopSiteDefault: Boolean = false,
    val browserKeepAwake: Boolean = false,
    val browserRotationLocked: Boolean = false,
    val browserBrightness: Float = 1.0f,
    val browserSearchEngine: String = "https://www.google.com/search?q=",
    val browserDownloadThreads: Int = 8,
    val youtubeApiKey: String = "",
    val updateRepoSlug: String = AppPreferencesRepository.DEFAULT_UPDATE_REPO_SLUG,
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val skippedVersionTag: String = "",
    val hiddenTrackFingerprints: Set<String> = emptySet(),
    val launcherIconStyle: String = "GLASS_G",
    val swipeToChangeEnabled: Boolean = true,
    // Sound feedback (ON by default)
    val soundEffectsEnabled: Boolean = true,
    val soundOnButtons: Boolean = true,
    val soundOnTabs: Boolean = true,
    val soundOnTogglesSliders: Boolean = true,
    val soundOnTrackChange: Boolean = true,
    val soundOnBassFull: Boolean = true,
    // Haptic feedback (OFF by default)
    val hapticsEnabled: Boolean = false,
    val hapticOnBassBeat: Boolean = true,
    val hapticOnButtons: Boolean = true,
    val hapticOnTabs: Boolean = true,
    val hapticOnTogglesSliders: Boolean = true,
    val hapticOnTrackChange: Boolean = true,
    val bassVibrationIntensity: Float = 0.65f,
    val protocol69Unlocked: Boolean = false,
    val protocol69Enabled: Boolean = false
)

class AppPreferencesRepository(private val context: Context) {
    companion object {
        const val DEFAULT_UPDATE_REPO_SLUG = "aryanxas/Gala_player"
    }
    private object Keys {
        val ATMOSPHERE = stringPreferencesKey("atmosphere_mode")
        val DYNAMIC_ART = booleanPreferencesKey("dynamic_art_enabled")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val VISUALIZER_SENSITIVITY = floatPreferencesKey("visualizer_sensitivity")
        val VISUALIZER_BOUNCE = floatPreferencesKey("visualizer_bounce")
        val VISUALIZER_DAMPING = floatPreferencesKey("visualizer_damping")
        val VISUALIZER_GLOW = floatPreferencesKey("visualizer_glow")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val ACTIVE_EQ_PRESET = stringPreferencesKey("active_eq_preset_id")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT = stringPreferencesKey("repeat_mode")
        val LAST_TRACK = stringPreferencesKey("last_played_fingerprint")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup_enabled")
        val LAST_DRIVE_BACKUP = longPreferencesKey("last_drive_backup_ms")
        val DRIVE_EMAIL = stringPreferencesKey("drive_account_email")
        val DRIVE_FILE_ID = stringPreferencesKey("drive_backup_file_id")
        val SCAN_FOLDERS = stringPreferencesKey("scan_folders_csv")
        val BUNDLED_MUSIC_SEEDED = booleanPreferencesKey("bundled_music_seeded")
        val BROWSER_DARK_MODE = booleanPreferencesKey("browser_dark_mode_enabled")
        val BROWSER_DESKTOP_SITE = booleanPreferencesKey("browser_desktop_site_default")
        val BROWSER_KEEP_AWAKE = booleanPreferencesKey("browser_keep_awake")
        val BROWSER_ROTATION_LOCKED = booleanPreferencesKey("browser_rotation_locked")
        val BROWSER_BRIGHTNESS = floatPreferencesKey("browser_brightness")
        val BROWSER_SEARCH_ENGINE = stringPreferencesKey("browser_search_engine")
        val BROWSER_DOWNLOAD_THREADS = intPreferencesKey("browser_download_threads")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_ms")
        val SKIPPED_VERSION_TAG = stringPreferencesKey("skipped_version_tag")
        val HIDDEN_TRACKS = stringSetPreferencesKey("hidden_track_fingerprints")
        val LAUNCHER_ICON_STYLE = stringPreferencesKey("launcher_icon_style")
        val SWIPE_TO_CHANGE = booleanPreferencesKey("swipe_to_change_enabled")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val SOUND_ON_BUTTONS = booleanPreferencesKey("sound_on_buttons")
        val SOUND_ON_TABS = booleanPreferencesKey("sound_on_tabs")
        val SOUND_ON_TOGGLES_SLIDERS = booleanPreferencesKey("sound_on_toggles_sliders")
        val SOUND_ON_TRACK_CHANGE = booleanPreferencesKey("sound_on_track_change")
        val SOUND_ON_BASS_FULL = booleanPreferencesKey("sound_on_bass_full")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val HAPTIC_ON_BASS_BEAT = booleanPreferencesKey("haptic_on_bass_beat")
        val HAPTIC_ON_BUTTONS = booleanPreferencesKey("haptic_on_buttons")
        val HAPTIC_ON_TABS = booleanPreferencesKey("haptic_on_tabs")
        val HAPTIC_ON_TOGGLES_SLIDERS = booleanPreferencesKey("haptic_on_toggles_sliders")
        val HAPTIC_ON_TRACK_CHANGE = booleanPreferencesKey("haptic_on_track_change")
        val BASS_VIBRATION_INTENSITY = floatPreferencesKey("bass_vibration_intensity")
        val PROTOCOL_69_UNLOCKED = booleanPreferencesKey("protocol_69_unlocked")
        val PROTOCOL_69_ENABLED = booleanPreferencesKey("protocol_69_enabled")
    }

    val preferences: Flow<GalaPreferences> = context.galaDataStore.data.map { prefs ->
        GalaPreferences(
            atmosphereMode = prefs[Keys.ATMOSPHERE]?.let { name ->
                AtmosphereMode.entries.firstOrNull { it.name == name }
            } ?: AtmosphereMode.VELVET,
            dynamicArtEnabled = prefs[Keys.DYNAMIC_ART] ?: true,
            offlineMode = prefs[Keys.OFFLINE_MODE] ?: false,
            visualizerStyle = prefs[Keys.VISUALIZER_STYLE]?.let { name ->
                VisualizerStyle.entries.firstOrNull { it.name == name }
            } ?: VisualizerStyle.HALO,
            visualizerSensitivity = prefs[Keys.VISUALIZER_SENSITIVITY] ?: 1.25f,
            visualizerBounce = prefs[Keys.VISUALIZER_BOUNCE] ?: 1.15f,
            visualizerDamping = prefs[Keys.VISUALIZER_DAMPING] ?: 0.62f,
            visualizerGlow = prefs[Keys.VISUALIZER_GLOW] ?: 1.0f,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
            activeEqPresetId = prefs[Keys.ACTIVE_EQ_PRESET] ?: "builtin_cozy",
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.60f, 1.40f),
            sortOption = prefs[Keys.SORT_OPTION]?.let { name ->
                SortOption.entries.firstOrNull { it.name == name }
            } ?: SortOption.BPM_ASC,
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            repeatMode = prefs[Keys.REPEAT]?.let { name ->
                RepeatModeState.entries.firstOrNull { it.name == name }
            } ?: RepeatModeState.ALL,
            lastPlayedFingerprint = prefs[Keys.LAST_TRACK] ?: "",
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP] ?: false,
            lastDriveBackupMs = prefs[Keys.LAST_DRIVE_BACKUP] ?: 0L,
            driveAccountEmail = prefs[Keys.DRIVE_EMAIL] ?: "",
            driveBackupFileId = prefs[Keys.DRIVE_FILE_ID] ?: "",
            scanFoldersCsv = prefs[Keys.SCAN_FOLDERS] ?: "",
            bundledMusicSeeded = prefs[Keys.BUNDLED_MUSIC_SEEDED] ?: false,
            browserDarkModeEnabled = prefs[Keys.BROWSER_DARK_MODE] ?: true,
            browserDesktopSiteDefault = prefs[Keys.BROWSER_DESKTOP_SITE] ?: false,
            browserKeepAwake = prefs[Keys.BROWSER_KEEP_AWAKE] ?: false,
            browserRotationLocked = prefs[Keys.BROWSER_ROTATION_LOCKED] ?: false,
            browserBrightness = (prefs[Keys.BROWSER_BRIGHTNESS] ?: 1.0f).coerceIn(0.20f, 1.0f),
            browserSearchEngine = prefs[Keys.BROWSER_SEARCH_ENGINE] ?: "https://www.google.com/search?q=",
            browserDownloadThreads = (prefs[Keys.BROWSER_DOWNLOAD_THREADS] ?: 8).coerceIn(1, 16),
            youtubeApiKey = prefs[Keys.YOUTUBE_API_KEY] ?: "",
            updateRepoSlug = DEFAULT_UPDATE_REPO_SLUG,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            skippedVersionTag = prefs[Keys.SKIPPED_VERSION_TAG] ?: "",
            hiddenTrackFingerprints = prefs[Keys.HIDDEN_TRACKS] ?: emptySet(),
            launcherIconStyle = prefs[Keys.LAUNCHER_ICON_STYLE] ?: "GLASS_G",
            swipeToChangeEnabled = prefs[Keys.SWIPE_TO_CHANGE] ?: true,
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true,
            soundOnButtons = prefs[Keys.SOUND_ON_BUTTONS] ?: true,
            soundOnTabs = prefs[Keys.SOUND_ON_TABS] ?: true,
            soundOnTogglesSliders = prefs[Keys.SOUND_ON_TOGGLES_SLIDERS] ?: true,
            soundOnTrackChange = prefs[Keys.SOUND_ON_TRACK_CHANGE] ?: true,
            soundOnBassFull = prefs[Keys.SOUND_ON_BASS_FULL] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: false,
            hapticOnBassBeat = prefs[Keys.HAPTIC_ON_BASS_BEAT] ?: true,
            hapticOnButtons = prefs[Keys.HAPTIC_ON_BUTTONS] ?: true,
            hapticOnTabs = prefs[Keys.HAPTIC_ON_TABS] ?: true,
            hapticOnTogglesSliders = prefs[Keys.HAPTIC_ON_TOGGLES_SLIDERS] ?: true,
            hapticOnTrackChange = prefs[Keys.HAPTIC_ON_TRACK_CHANGE] ?: true,
            bassVibrationIntensity = (prefs[Keys.BASS_VIBRATION_INTENSITY] ?: 0.65f).coerceIn(0.15f, 1.0f),
            protocol69Unlocked = prefs[Keys.PROTOCOL_69_UNLOCKED] ?: false,
            protocol69Enabled = prefs[Keys.PROTOCOL_69_ENABLED] ?: false
        )
    }

    suspend fun getOnce(): GalaPreferences = preferences.first()

    suspend fun setAtmosphereMode(mode: AtmosphereMode) {
        context.galaDataStore.edit { it[Keys.ATMOSPHERE] = mode.name }
    }

    suspend fun setDynamicArtEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.DYNAMIC_ART] = enabled }
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.galaDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setVisualizerSensitivity(value: Float) {
        context.galaDataStore.edit { it[Keys.VISUALIZER_SENSITIVITY] = value.coerceIn(0.4f, 2.5f) }
    }

    suspend fun setVisualizerBounce(value: Float) {
        context.galaDataStore.edit { it[Keys.VISUALIZER_BOUNCE] = value.coerceIn(0.2f, 2.0f) }
    }

    suspend fun setVisualizerDamping(value: Float) {
        context.galaDataStore.edit { it[Keys.VISUALIZER_DAMPING] = value.coerceIn(0.15f, 0.90f) }
    }

    suspend fun setVisualizerGlow(value: Float) {
        context.galaDataStore.edit { it[Keys.VISUALIZER_GLOW] = value.coerceIn(0.2f, 1.8f) }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun setActiveEqPresetId(id: String) {
        context.galaDataStore.edit { it[Keys.ACTIVE_EQ_PRESET] = id }
    }

    suspend fun setPlaybackSpeed(rate: Float) {
        context.galaDataStore.edit { it[Keys.PLAYBACK_SPEED] = rate.coerceIn(0.60f, 1.40f) }
    }

    suspend fun resetStudioPreferences() {
        context.galaDataStore.edit {
            it[Keys.ATMOSPHERE] = AtmosphereMode.VELVET.name
            it[Keys.DYNAMIC_ART] = true
            it[Keys.OFFLINE_MODE] = false
            it[Keys.VISUALIZER_STYLE] = VisualizerStyle.HALO.name
            it[Keys.VISUALIZER_SENSITIVITY] = 1.25f
            it[Keys.VISUALIZER_BOUNCE] = 1.15f
            it[Keys.VISUALIZER_DAMPING] = 0.62f
            it[Keys.VISUALIZER_GLOW] = 1.0f
            it[Keys.EQ_ENABLED] = true
            it[Keys.ACTIVE_EQ_PRESET] = "builtin_flat"
            it[Keys.PLAYBACK_SPEED] = 1.0f
            it[Keys.SWIPE_TO_CHANGE] = true
            it[Keys.SOUND_EFFECTS_ENABLED] = true
            it[Keys.SOUND_ON_BUTTONS] = true
            it[Keys.SOUND_ON_TABS] = true
            it[Keys.SOUND_ON_TOGGLES_SLIDERS] = true
            it[Keys.SOUND_ON_TRACK_CHANGE] = true
            it[Keys.SOUND_ON_BASS_FULL] = true
            it[Keys.HAPTICS_ENABLED] = false
            it[Keys.HAPTIC_ON_BASS_BEAT] = true
            it[Keys.HAPTIC_ON_BUTTONS] = true
            it[Keys.HAPTIC_ON_TABS] = true
            it[Keys.HAPTIC_ON_TOGGLES_SLIDERS] = true
            it[Keys.HAPTIC_ON_TRACK_CHANGE] = true
            it[Keys.BASS_VIBRATION_INTENSITY] = 0.65f
        }
    }

    suspend fun setSortOption(option: SortOption) {
        context.galaDataStore.edit { it[Keys.SORT_OPTION] = option.name }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeState) {
        context.galaDataStore.edit { it[Keys.REPEAT] = mode.name }
    }

    suspend fun setLastPlayedFingerprint(fingerprint: String) {
        context.galaDataStore.edit { it[Keys.LAST_TRACK] = fingerprint }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.AUTO_BACKUP] = enabled }
    }

    suspend fun updateDriveSyncMeta(email: String, fileId: String, timestampMs: Long) {
        context.galaDataStore.edit {
            it[Keys.DRIVE_EMAIL] = email
            it[Keys.DRIVE_FILE_ID] = fileId
            it[Keys.LAST_DRIVE_BACKUP] = timestampMs
        }
    }

    suspend fun clearDriveAccount() {
        context.galaDataStore.edit {
            it[Keys.DRIVE_EMAIL] = ""
            it[Keys.DRIVE_FILE_ID] = ""
            it[Keys.AUTO_BACKUP] = false
        }
    }

    suspend fun addScanFolderUri(uriString: String) {
        context.galaDataStore.edit { prefs ->
            val current = prefs[Keys.SCAN_FOLDERS]
                ?.split('|')
                ?.filter { it.isNotBlank() }
                ?.toMutableSet() ?: mutableSetOf()
            current.add(uriString)
            prefs[Keys.SCAN_FOLDERS] = current.joinToString("|")
        }
    }

    suspend fun setBundledMusicSeeded(seeded: Boolean) {
        context.galaDataStore.edit { it[Keys.BUNDLED_MUSIC_SEEDED] = seeded }
    }

    suspend fun setBrowserDarkModeEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_DARK_MODE] = enabled }
    }

    suspend fun setBrowserDesktopSiteDefault(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_DESKTOP_SITE] = enabled }
    }

    suspend fun setBrowserKeepAwake(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_KEEP_AWAKE] = enabled }
    }

    suspend fun setBrowserRotationLocked(locked: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_ROTATION_LOCKED] = locked }
    }

    suspend fun setBrowserBrightness(level: Float) {
        context.galaDataStore.edit { it[Keys.BROWSER_BRIGHTNESS] = level.coerceIn(0.20f, 1.0f) }
    }

    suspend fun setBrowserSearchEngine(template: String) {
        context.galaDataStore.edit { it[Keys.BROWSER_SEARCH_ENGINE] = template }
    }

    suspend fun setBrowserDownloadThreads(threads: Int) {
        context.galaDataStore.edit { it[Keys.BROWSER_DOWNLOAD_THREADS] = threads.coerceIn(1, 16) }
    }

    suspend fun setYoutubeApiKey(apiKey: String) {
        context.galaDataStore.edit { it[Keys.YOUTUBE_API_KEY] = apiKey.trim() }
    }

    suspend fun setUpdateRepoSlug(slug: String) {
        context.galaDataStore.edit { it[Keys.UPDATE_REPO_SLUG] = slug.trim() }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.galaDataStore.edit { it[Keys.LAST_UPDATE_CHECK] = timestampMs }
    }

    suspend fun setSkippedVersionTag(tag: String) {
        context.galaDataStore.edit { it[Keys.SKIPPED_VERSION_TAG] = tag.trim() }
    }

    suspend fun hideTrack(fingerprint: String) {
        if (fingerprint.isBlank()) return
        context.galaDataStore.edit { prefs ->
            val updated = (prefs[Keys.HIDDEN_TRACKS] ?: emptySet()).toMutableSet()
            updated.add(fingerprint)
            prefs[Keys.HIDDEN_TRACKS] = updated
        }
    }

    suspend fun unhideTrack(fingerprint: String) {
        if (fingerprint.isBlank()) return
        context.galaDataStore.edit { prefs ->
            val updated = (prefs[Keys.HIDDEN_TRACKS] ?: emptySet()).toMutableSet()
            updated.remove(fingerprint)
            prefs[Keys.HIDDEN_TRACKS] = updated
        }
    }

    suspend fun unhideAllTracks() {
        context.galaDataStore.edit { prefs ->
            prefs[Keys.HIDDEN_TRACKS] = emptySet()
        }
    }

    suspend fun setLauncherIconStyle(styleId: String) {
        context.galaDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_ICON_STYLE] = styleId
        }
    }

    suspend fun setSwipeToChangeEnabled(enabled: Boolean) {
        context.galaDataStore.edit { prefs ->
            prefs[Keys.SWIPE_TO_CHANGE] = enabled
        }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SOUND_EFFECTS_ENABLED] = enabled }
    }

    suspend fun setSoundOnButtons(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SOUND_ON_BUTTONS] = enabled }
    }

    suspend fun setSoundOnTabs(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SOUND_ON_TABS] = enabled }
    }

    suspend fun setSoundOnTogglesSliders(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SOUND_ON_TOGGLES_SLIDERS] = enabled }
    }

    suspend fun setSoundOnTrackChange(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SOUND_ON_TRACK_CHANGE] = enabled }
    }

    suspend fun setSoundOnBassFull(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.SOUND_ON_BASS_FULL] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setHapticOnBassBeat(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.HAPTIC_ON_BASS_BEAT] = enabled }
    }

    suspend fun setHapticOnButtons(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.HAPTIC_ON_BUTTONS] = enabled }
    }

    suspend fun setHapticOnTabs(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.HAPTIC_ON_TABS] = enabled }
    }

    suspend fun setHapticOnTogglesSliders(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.HAPTIC_ON_TOGGLES_SLIDERS] = enabled }
    }

    suspend fun setHapticOnTrackChange(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.HAPTIC_ON_TRACK_CHANGE] = enabled }
    }

    suspend fun setBassVibrationIntensity(intensity: Float) {
        context.galaDataStore.edit { it[Keys.BASS_VIBRATION_INTENSITY] = intensity.coerceIn(0.15f, 1.0f) }
    }

    suspend fun setProtocol69State(unlocked: Boolean, enabled: Boolean) {
        context.galaDataStore.edit {
            it[Keys.PROTOCOL_69_UNLOCKED] = unlocked
            it[Keys.PROTOCOL_69_ENABLED] = enabled
        }
    }

    suspend fun setProtocol69Enabled(enabled: Boolean) {
        context.galaDataStore.edit {
            it[Keys.PROTOCOL_69_ENABLED] = enabled
            if (enabled) it[Keys.PROTOCOL_69_UNLOCKED] = true
        }
    }
}
