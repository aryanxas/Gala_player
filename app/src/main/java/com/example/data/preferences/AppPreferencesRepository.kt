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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.galaDataStore: DataStore<Preferences> by preferencesDataStore(name = "gala_preferences")

enum class UiScalePreset(val label: String, val percentLabel: String, val scaleFactor: Float) {
    COMPACT("Compact", "85%", 0.85f),
    BALANCED("Balanced", "92%", 0.92f),
    DEFAULT("Default", "100%", 1.00f),
    LARGE("Large", "110%", 1.10f)
}

data class GalaPreferences(
    val uiScalePreset: UiScalePreset = UiScalePreset.COMPACT,
    val selectedFontId: String = "system_default",
    val fontScope: com.example.ui.theme.FontScope = com.example.ui.theme.FontScope.WHOLE_APP,
    val textWeightLevel: com.example.ui.theme.TextWeightLevel = com.example.ui.theme.TextWeightLevel.REGULAR,
    val playlistPreloadFullCount: Int = 0,
    val glassConfig: com.example.ui.theme.GlassConfig = com.example.ui.theme.GlassConfig(),
    val atmosphereMode: AtmosphereMode = AtmosphereMode.VELVET,
    val dynamicArtEnabled: Boolean = true,
    val offlineMode: Boolean = false,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.HALO,
    val eyeLayoutMode: String = "AUTO",
    val eyeSpinIntensity: String = "SYNC",
    val visualizerSensitivity: Float = 1.25f,
    val visualizerBounce: Float = 1.15f,
    val visualizerDamping: Float = 0.62f,
    val visualizerGlow: Float = 1.0f,
    val eqEnabled: Boolean = false,
    val activeEqPresetId: String = "builtin_cozy",
    val playbackSpeed: Float = 1.0f,
    val sortOption: SortOption = SortOption.BPM_ASC,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.ALL,
    val lastPlayedFingerprint: String = "",
    val scanFoldersCsv: String = "",
    val bundledMusicSeeded: Boolean = false,
    val browserDarkModeEnabled: Boolean = true,
    val browserDesktopSiteDefault: Boolean = false,
    val browserKeepAwake: Boolean = false,
    val browserRotationLocked: Boolean = false,
    val browserBrightness: Float = 1.0f,
    val browserSearchEngine: String = "https://www.google.com/search?q=",
    val browserDownloadThreads: Int = 8,
    val browserShieldsEnabled: Boolean = true,
    val browserShieldsDisabledHosts: Set<String> = emptySet(),
    val browserShieldsLevel: com.example.browser.ShieldsLevel = com.example.browser.ShieldsLevel.MAX,
    val browserShieldsSiteOverrides: String = "",
    val browserShieldsHostAllowlist: Set<String> = emptySet(),
    val browserBottomToolbar: Boolean = false,
    val browserForceDarkWeb: Boolean = false,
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
    // Haptic feedback (ON by default)
    val hapticsEnabled: Boolean = true,
    val hapticOnBassBeat: Boolean = false,
    val hapticOnButtons: Boolean = true,
    val hapticOnTabs: Boolean = true,
    val hapticOnTogglesSliders: Boolean = true,
    val hapticOnTrackChange: Boolean = true,
    val bassVibrationIntensity: Float = 0.65f,
    val protocol69Unlocked: Boolean = false,
    val protocol69Enabled: Boolean = false,
    val tastePrefs: com.example.engine.taste.TastePrefs = com.example.engine.taste.TastePrefs(),
    val videoQualityPreference: com.example.playback.VideoQualityPreference = com.example.playback.VideoQualityPreference.DEFAULT,
    val audioQualityPreference: com.example.playback.AudioQualityPreference = com.example.playback.AudioQualityPreference.DEFAULT,
    val offlineMediaCacheMaxMb: Int = 500,
    val portraitQuickActionsCsv: String = AppPreferencesRepository.DEFAULT_PORTRAIT_QUICK_ACTIONS,
    val earbudSingleTapAction: com.example.playback.EarbudTapAction = com.example.playback.EarbudTapAction.PLAY_PAUSE,
    val earbudDoubleTapAction: com.example.playback.EarbudTapAction = com.example.playback.EarbudTapAction.PAUSE_STOP,
    val earbudTripleTapAction: com.example.playback.EarbudTapAction = com.example.playback.EarbudTapAction.NEXT,
    val homeSeedTitle: String = "",
    val homeSeedArtist: String = "",
    val homeSeedQuery: String = "",
    val homeSeedVideoId: String = ""
)

class AppPreferencesRepository(private val context: Context) {
    companion object {
        const val DEFAULT_UPDATE_REPO_SLUG = "aryanxas/Gala_player"
        const val DEFAULT_PORTRAIT_QUICK_ACTIONS = "FAVORITE,LYRICS,DISLIKE,EQUALIZER,INFO"
        val CACHE_SIZE_OPTIONS_MB = listOf(250, 500, 1024, 2048)
    }
    private object Keys {
        val UI_SCALE_PRESET = stringPreferencesKey("ui_scale_preset")
        val SELECTED_FONT_ID = stringPreferencesKey("selected_font_id")
        val FONT_SCOPE = stringPreferencesKey("font_scope")
        val TEXT_WEIGHT_LEVEL = stringPreferencesKey("text_weight_level")
        val PLAYLIST_PRELOAD_FULL_COUNT = intPreferencesKey("playlist_preload_full_count")
        val GLASS_PRESET = stringPreferencesKey("glass_preset")
        val GLASS_SURFACE_ALPHA = floatPreferencesKey("glass_surface_alpha")
        val GLASS_BLUR_DP = floatPreferencesKey("glass_blur_dp")
        val GLASS_WALLPAPER_DIM = floatPreferencesKey("glass_wallpaper_dim")
        val GLASS_RIM_INTENSITY = floatPreferencesKey("glass_rim_intensity")
        val GLASS_ANTI_BANDING_GRAIN = booleanPreferencesKey("glass_anti_banding_grain")
        val GLASS_DYNAMIC_COVER_ACCENT = booleanPreferencesKey("glass_dynamic_cover_accent")
        val GLASS_AUTO_REDUCE_BLUR = booleanPreferencesKey("glass_auto_reduce_blur")
        val GLASS_WALLPAPER_PATH = stringPreferencesKey("glass_wallpaper_path")
        val ATMOSPHERE = stringPreferencesKey("atmosphere_mode")
        val DYNAMIC_ART = booleanPreferencesKey("dynamic_art_enabled")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val EYE_LAYOUT_MODE = stringPreferencesKey("eye_layout_mode")
        val EYE_SPIN_INTENSITY = stringPreferencesKey("eye_spin_intensity")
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
        val SCAN_FOLDERS = stringPreferencesKey("scan_folders_csv")
        val BUNDLED_MUSIC_SEEDED = booleanPreferencesKey("bundled_music_seeded")
        val BROWSER_DARK_MODE = booleanPreferencesKey("browser_dark_mode_enabled")
        val BROWSER_DESKTOP_SITE = booleanPreferencesKey("browser_desktop_site_default")
        val BROWSER_KEEP_AWAKE = booleanPreferencesKey("browser_keep_awake")
        val BROWSER_ROTATION_LOCKED = booleanPreferencesKey("browser_rotation_locked")
        val BROWSER_BRIGHTNESS = floatPreferencesKey("browser_brightness")
        val BROWSER_SEARCH_ENGINE = stringPreferencesKey("browser_search_engine")
        val BROWSER_DOWNLOAD_THREADS = intPreferencesKey("browser_download_threads")
        val BROWSER_SHIELDS_ENABLED = booleanPreferencesKey("browser_shields_enabled")
        val BROWSER_SHIELDS_DISABLED_HOSTS = stringSetPreferencesKey("browser_shields_disabled_hosts")
        val BROWSER_SHIELDS_LEVEL = stringPreferencesKey("browser_shields_level")
        val BROWSER_SHIELDS_SITE_OVERRIDES = stringPreferencesKey("browser_shields_site_overrides")
        val BROWSER_SHIELDS_HOST_ALLOWLIST = stringSetPreferencesKey("browser_shields_host_allowlist")
        val BROWSER_BOTTOM_TOOLBAR = booleanPreferencesKey("browser_bottom_toolbar")
        val BROWSER_FORCE_DARK_WEB = booleanPreferencesKey("browser_force_dark_web")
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
        val TASTE_ONLINE_ENRICH = booleanPreferencesKey("taste_online_enrich_enabled")
        val TASTE_INCLUDE_SOUNDCLOUD = booleanPreferencesKey("taste_include_soundcloud")
        val TASTE_HISTORY_PAUSED = booleanPreferencesKey("taste_history_paused")
        val TASTE_DISCOVERY_BALANCE = floatPreferencesKey("taste_discovery_balance")
        val TASTE_COLD_START_SEEDS = stringSetPreferencesKey("taste_cold_start_seeds")
        val TASTE_SELECTED_GENRES = stringSetPreferencesKey("taste_selected_genres")
        val TASTE_PREFERRED_SUBGENRES = stringSetPreferencesKey("taste_preferred_subgenres")
        val TASTE_PREFERRED_MOODS = stringSetPreferencesKey("taste_preferred_moods")
        val TASTE_PREFERRED_LANGUAGES = stringSetPreferencesKey("taste_preferred_languages")
        val TASTE_EXCLUDED_GENRES = stringSetPreferencesKey("taste_excluded_genres")
        val TASTE_PERSONALIZATION_ENABLED = booleanPreferencesKey("taste_personalization_enabled")
        val TASTE_SELECTED_GENRE_RATIO = floatPreferencesKey("taste_selected_genre_ratio")
        val TASTE_RELATED_BEHAVIOR_RATIO = floatPreferencesKey("taste_related_behavior_ratio")
        val TASTE_DISCOVERY_RATIO = floatPreferencesKey("taste_discovery_ratio")
        val TASTE_CREATED_AT_MS = longPreferencesKey("taste_created_at_ms")
        val TASTE_UPDATED_AT_MS = longPreferencesKey("taste_updated_at_ms")
        val VIDEO_QUALITY_PREFERENCE = stringPreferencesKey("video_quality_preference")
        val AUDIO_QUALITY_PREFERENCE = stringPreferencesKey("audio_quality_preference")
        val OFFLINE_MEDIA_CACHE_MAX_MB = intPreferencesKey("offline_media_cache_max_mb")
        val PORTRAIT_QUICK_ACTIONS = stringPreferencesKey("portrait_quick_actions_csv")
        val EARBUD_SINGLE_TAP = stringPreferencesKey("earbud_single_tap_action")
        val EARBUD_DOUBLE_TAP = stringPreferencesKey("earbud_double_tap_action")
        val EARBUD_TRIPLE_TAP = stringPreferencesKey("earbud_triple_tap_action")
        val HOME_SEED_TITLE = stringPreferencesKey("home_seed_title")
        val HOME_SEED_ARTIST = stringPreferencesKey("home_seed_artist")
        val HOME_SEED_QUERY = stringPreferencesKey("home_seed_query")
        val HOME_SEED_VIDEO_ID = stringPreferencesKey("home_seed_video_id")
    }

    val preferences: Flow<GalaPreferences> = context.galaDataStore.data.map { prefs ->
        GalaPreferences(
            uiScalePreset = prefs[Keys.UI_SCALE_PRESET]?.let { name ->
                UiScalePreset.entries.firstOrNull { it.name == name }
            } ?: UiScalePreset.COMPACT,
            selectedFontId = prefs[Keys.SELECTED_FONT_ID] ?: "system_default",
            fontScope = prefs[Keys.FONT_SCOPE]?.let { name ->
                com.example.ui.theme.FontScope.entries.firstOrNull { it.name == name }
            } ?: com.example.ui.theme.FontScope.WHOLE_APP,
            textWeightLevel = com.example.ui.theme.TextWeightLevel.fromName(prefs[Keys.TEXT_WEIGHT_LEVEL]),
            playlistPreloadFullCount = (prefs[Keys.PLAYLIST_PRELOAD_FULL_COUNT] ?: 0).coerceIn(0, 15),
            glassConfig = com.example.ui.theme.GlassConfig(
                preset = prefs[Keys.GLASS_PRESET]?.let { name ->
                    com.example.ui.theme.GlassPreset.entries.firstOrNull { it.name == name }
                } ?: com.example.ui.theme.GlassPreset.BALANCED,
                surfaceAlpha = (prefs[Keys.GLASS_SURFACE_ALPHA] ?: com.example.ui.theme.DEFAULT_GLASS_TINT_ALPHA).coerceIn(0.06f, 0.48f),
                blurRadiusDp = (prefs[Keys.GLASS_BLUR_DP] ?: com.example.ui.theme.LOCKED_BOTTOM_BAR_BLUR_DP).coerceIn(0f, 24f),
                wallpaperDimAlpha = (prefs[Keys.GLASS_WALLPAPER_DIM] ?: 0.15f).coerceIn(0f, 0.45f),
                rimIntensity = (prefs[Keys.GLASS_RIM_INTENSITY] ?: 1.0f).coerceIn(0f, 1f),
                antiBandingGrain = prefs[Keys.GLASS_ANTI_BANDING_GRAIN] ?: true,
                dynamicCoverAccent = prefs[Keys.GLASS_DYNAMIC_COVER_ACCENT] ?: false,
                autoReduceBlur = prefs[Keys.GLASS_AUTO_REDUCE_BLUR] ?: true,
                wallpaperPath = prefs[Keys.GLASS_WALLPAPER_PATH]?.takeIf { it.isNotBlank() }
            ),
            atmosphereMode = prefs[Keys.ATMOSPHERE]?.let { name ->
                AtmosphereMode.entries.firstOrNull { it.name == name }
            } ?: AtmosphereMode.VELVET,
            dynamicArtEnabled = prefs[Keys.DYNAMIC_ART] ?: true,
            offlineMode = prefs[Keys.OFFLINE_MODE] ?: false,
            visualizerStyle = prefs[Keys.VISUALIZER_STYLE]?.let { name ->
                when (name) {
                    "NEON_MATRIX" -> VisualizerStyle.FULL_SIMPLE
                    "WAVE", "HORIZON" -> VisualizerStyle.RIBBON
                    else -> VisualizerStyle.entries.firstOrNull { it.name == name }
                }
            } ?: VisualizerStyle.HALO,
            eyeLayoutMode = prefs[Keys.EYE_LAYOUT_MODE] ?: "AUTO",
            eyeSpinIntensity = prefs[Keys.EYE_SPIN_INTENSITY] ?: "SYNC",
            visualizerSensitivity = prefs[Keys.VISUALIZER_SENSITIVITY] ?: 1.25f,
            visualizerBounce = prefs[Keys.VISUALIZER_BOUNCE] ?: 1.15f,
            visualizerDamping = prefs[Keys.VISUALIZER_DAMPING] ?: 0.62f,
            visualizerGlow = prefs[Keys.VISUALIZER_GLOW] ?: 1.0f,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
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
            scanFoldersCsv = prefs[Keys.SCAN_FOLDERS] ?: "",
            bundledMusicSeeded = prefs[Keys.BUNDLED_MUSIC_SEEDED] ?: false,
            browserDarkModeEnabled = prefs[Keys.BROWSER_DARK_MODE] ?: true,
            browserDesktopSiteDefault = prefs[Keys.BROWSER_DESKTOP_SITE] ?: false,
            browserKeepAwake = prefs[Keys.BROWSER_KEEP_AWAKE] ?: false,
            browserRotationLocked = prefs[Keys.BROWSER_ROTATION_LOCKED] ?: false,
            browserBrightness = (prefs[Keys.BROWSER_BRIGHTNESS] ?: 1.0f).coerceIn(0.20f, 1.0f),
            browserSearchEngine = (prefs[Keys.BROWSER_SEARCH_ENGINE] ?: "https://www.google.com/search?q=").let { saved ->
                if (saved.contains("duckduckgo.com", ignoreCase = true)) {
                    "https://search.brave.com/search?q="
                } else {
                    saved
                }
            },
            browserDownloadThreads = (prefs[Keys.BROWSER_DOWNLOAD_THREADS] ?: 8).coerceIn(1, 16),
            browserShieldsEnabled = prefs[Keys.BROWSER_SHIELDS_ENABLED] ?: true,
            browserShieldsDisabledHosts = prefs[Keys.BROWSER_SHIELDS_DISABLED_HOSTS] ?: emptySet(),
            browserShieldsLevel = com.example.browser.ShieldsLevel.fromName(prefs[Keys.BROWSER_SHIELDS_LEVEL]),
            browserShieldsSiteOverrides = prefs[Keys.BROWSER_SHIELDS_SITE_OVERRIDES] ?: "",
            browserShieldsHostAllowlist = prefs[Keys.BROWSER_SHIELDS_HOST_ALLOWLIST] ?: emptySet(),
            browserBottomToolbar = prefs[Keys.BROWSER_BOTTOM_TOOLBAR] ?: false,
            browserForceDarkWeb = prefs[Keys.BROWSER_FORCE_DARK_WEB] ?: false,
            updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG]?.takeIf { it.isNotBlank() } ?: DEFAULT_UPDATE_REPO_SLUG,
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
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            hapticOnBassBeat = prefs[Keys.HAPTIC_ON_BASS_BEAT] ?: false,
            hapticOnButtons = prefs[Keys.HAPTIC_ON_BUTTONS] ?: true,
            hapticOnTabs = prefs[Keys.HAPTIC_ON_TABS] ?: true,
            hapticOnTogglesSliders = prefs[Keys.HAPTIC_ON_TOGGLES_SLIDERS] ?: true,
            hapticOnTrackChange = prefs[Keys.HAPTIC_ON_TRACK_CHANGE] ?: true,
            bassVibrationIntensity = (prefs[Keys.BASS_VIBRATION_INTENSITY] ?: 0.65f).coerceIn(0.15f, 1.0f),
            protocol69Unlocked = prefs[Keys.PROTOCOL_69_UNLOCKED] ?: false,
            protocol69Enabled = prefs[Keys.PROTOCOL_69_ENABLED] ?: false,
            tastePrefs = com.example.engine.taste.TastePrefs(
                onlineEnrichmentEnabled = prefs[Keys.TASTE_ONLINE_ENRICH] ?: true,
                includeSoundCloudInTaste = prefs[Keys.TASTE_INCLUDE_SOUNDCLOUD] ?: true,
                historyPaused = prefs[Keys.TASTE_HISTORY_PAUSED] ?: false,
                discoveryBalance = (prefs[Keys.TASTE_DISCOVERY_BALANCE] ?: 0.10f).coerceIn(0f, 1f),
                coldStartSeeds = prefs[Keys.TASTE_COLD_START_SEEDS] ?: emptySet(),
                selectedGenres = prefs[Keys.TASTE_SELECTED_GENRES] ?: emptySet(),
                preferredSubgenres = prefs[Keys.TASTE_PREFERRED_SUBGENRES] ?: emptySet(),
                preferredMoods = prefs[Keys.TASTE_PREFERRED_MOODS] ?: emptySet(),
                preferredLanguages = prefs[Keys.TASTE_PREFERRED_LANGUAGES] ?: emptySet(),
                excludedGenres = prefs[Keys.TASTE_EXCLUDED_GENRES] ?: emptySet(),
                personalizationEnabled = prefs[Keys.TASTE_PERSONALIZATION_ENABLED] ?: true,
                selectedGenreRatio = (prefs[Keys.TASTE_SELECTED_GENRE_RATIO] ?: 0.70f).coerceIn(0f, 1f),
                relatedBehaviorRatio = (prefs[Keys.TASTE_RELATED_BEHAVIOR_RATIO] ?: 0.20f).coerceIn(0f, 1f),
                discoveryRatio = (prefs[Keys.TASTE_DISCOVERY_RATIO] ?: 0.10f).coerceIn(0f, 1f),
                tasteCreatedAtMs = prefs[Keys.TASTE_CREATED_AT_MS] ?: 0L,
                tasteUpdatedAtMs = prefs[Keys.TASTE_UPDATED_AT_MS] ?: 0L
            ),
            videoQualityPreference = com.example.playback.VideoQualityPreference.fromStorage(prefs[Keys.VIDEO_QUALITY_PREFERENCE]),
            audioQualityPreference = com.example.playback.AudioQualityPreference.fromStorage(prefs[Keys.AUDIO_QUALITY_PREFERENCE]),
            offlineMediaCacheMaxMb = (prefs[Keys.OFFLINE_MEDIA_CACHE_MAX_MB] ?: 500).coerceIn(100, 4096),
            portraitQuickActionsCsv = prefs[Keys.PORTRAIT_QUICK_ACTIONS] ?: DEFAULT_PORTRAIT_QUICK_ACTIONS,
            earbudSingleTapAction = com.example.playback.EarbudTapAction.fromStorage(
                prefs[Keys.EARBUD_SINGLE_TAP],
                com.example.playback.EarbudTapAction.PLAY_PAUSE
            ),
            earbudDoubleTapAction = com.example.playback.EarbudTapAction.fromStorage(
                prefs[Keys.EARBUD_DOUBLE_TAP],
                com.example.playback.EarbudTapAction.PAUSE_STOP
            ),
            earbudTripleTapAction = com.example.playback.EarbudTapAction.fromStorage(
                prefs[Keys.EARBUD_TRIPLE_TAP],
                com.example.playback.EarbudTapAction.NEXT
            ),
            homeSeedTitle = prefs[Keys.HOME_SEED_TITLE] ?: "",
            homeSeedArtist = prefs[Keys.HOME_SEED_ARTIST] ?: "",
            homeSeedQuery = prefs[Keys.HOME_SEED_QUERY] ?: "",
            homeSeedVideoId = prefs[Keys.HOME_SEED_VIDEO_ID] ?: ""
        )
    }.distinctUntilChanged()

    suspend fun getOnce(): GalaPreferences = preferences.first()

    suspend fun setAtmosphereMode(mode: AtmosphereMode) {
        context.galaDataStore.edit { it[Keys.ATMOSPHERE] = mode.name }
    }

    suspend fun setDynamicArtEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.DYNAMIC_ART] = enabled }
    }

    suspend fun setUiScalePreset(preset: UiScalePreset) {
        context.galaDataStore.edit { it[Keys.UI_SCALE_PRESET] = preset.name }
    }

    suspend fun setSelectedFontId(fontId: String) {
        context.galaDataStore.edit { it[Keys.SELECTED_FONT_ID] = fontId.ifBlank { "system_default" } }
    }

    suspend fun setFontScope(scope: com.example.ui.theme.FontScope) {
        context.galaDataStore.edit { it[Keys.FONT_SCOPE] = scope.name }
    }

    suspend fun setTextWeightLevel(level: com.example.ui.theme.TextWeightLevel) {
        context.galaDataStore.edit { it[Keys.TEXT_WEIGHT_LEVEL] = level.name }
    }

    suspend fun setPlaylistPreloadFullCount(count: Int) {
        context.galaDataStore.edit { it[Keys.PLAYLIST_PRELOAD_FULL_COUNT] = count.coerceIn(0, 15) }
    }

    suspend fun setGlassPreset(preset: com.example.ui.theme.GlassPreset) {
        context.galaDataStore.edit {
            it[Keys.GLASS_PRESET] = preset.name
            it[Keys.GLASS_SURFACE_ALPHA] = preset.surfaceAlpha
            it[Keys.GLASS_BLUR_DP] = preset.blurDp
        }
    }

    suspend fun setGlassSurfaceAlpha(alpha: Float) {
        context.galaDataStore.edit { it[Keys.GLASS_SURFACE_ALPHA] = alpha.coerceIn(0.04f, 0.85f) }
    }

    suspend fun setGlassBlurRadius(blurDp: Float) {
        context.galaDataStore.edit { it[Keys.GLASS_BLUR_DP] = blurDp.coerceIn(0f, 24f) }
    }

    suspend fun setGlassWallpaperDim(dimAlpha: Float) {
        context.galaDataStore.edit { it[Keys.GLASS_WALLPAPER_DIM] = dimAlpha.coerceIn(0f, 0.45f) }
    }

    suspend fun setGlassRimIntensity(intensity: Float) {
        context.galaDataStore.edit { it[Keys.GLASS_RIM_INTENSITY] = intensity.coerceIn(0f, 1f) }
    }

    suspend fun setGlassAntiBandingGrain(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.GLASS_ANTI_BANDING_GRAIN] = enabled }
    }

    suspend fun setGlassDynamicCoverAccent(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.GLASS_DYNAMIC_COVER_ACCENT] = enabled }
    }

    suspend fun setGlassAutoReduceBlur(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.GLASS_AUTO_REDUCE_BLUR] = enabled }
    }

    suspend fun setGlassWallpaperPath(path: String?) {
        context.galaDataStore.edit {
            if (path.isNullOrBlank()) {
                it.remove(Keys.GLASS_WALLPAPER_PATH)
            } else {
                it[Keys.GLASS_WALLPAPER_PATH] = path
            }
        }
    }

    suspend fun resetGlassPreferences() {
        context.galaDataStore.edit {
            it[Keys.GLASS_PRESET] = com.example.ui.theme.GlassPreset.BALANCED.name
            it[Keys.GLASS_SURFACE_ALPHA] = com.example.ui.theme.DEFAULT_GLASS_TINT_ALPHA
            it[Keys.GLASS_BLUR_DP] = com.example.ui.theme.LOCKED_BOTTOM_BAR_BLUR_DP
            it[Keys.GLASS_WALLPAPER_DIM] = 0.15f
            it[Keys.GLASS_RIM_INTENSITY] = 1.0f
            it[Keys.GLASS_ANTI_BANDING_GRAIN] = true
            it[Keys.GLASS_DYNAMIC_COVER_ACCENT] = false
            it[Keys.GLASS_AUTO_REDUCE_BLUR] = true
            it.remove(Keys.GLASS_WALLPAPER_PATH)
        }
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.galaDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setEyeLayoutMode(mode: String) {
        context.galaDataStore.edit { it[Keys.EYE_LAYOUT_MODE] = mode.ifBlank { "AUTO" } }
    }

    suspend fun setEyeSpinIntensity(intensity: String) {
        context.galaDataStore.edit { it[Keys.EYE_SPIN_INTENSITY] = intensity.ifBlank { "SYNC" } }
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

    suspend fun applyVisualizerPreset(sensitivity: Float, bounce: Float, damping: Float, glow: Float) {
        context.galaDataStore.edit {
            it[Keys.VISUALIZER_SENSITIVITY] = sensitivity.coerceIn(0.4f, 2.5f)
            it[Keys.VISUALIZER_BOUNCE] = bounce.coerceIn(0.2f, 2.0f)
            it[Keys.VISUALIZER_DAMPING] = damping.coerceIn(0.15f, 0.90f)
            it[Keys.VISUALIZER_GLOW] = glow.coerceIn(0.2f, 1.8f)
        }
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
            it[Keys.UI_SCALE_PRESET] = UiScalePreset.COMPACT.name
            it[Keys.SELECTED_FONT_ID] = "system_default"
            it[Keys.FONT_SCOPE] = com.example.ui.theme.FontScope.WHOLE_APP.name
            it[Keys.TEXT_WEIGHT_LEVEL] = com.example.ui.theme.TextWeightLevel.REGULAR.name
            it[Keys.GLASS_PRESET] = com.example.ui.theme.GlassPreset.BALANCED.name
            it[Keys.GLASS_SURFACE_ALPHA] = com.example.ui.theme.DEFAULT_GLASS_TINT_ALPHA
            it[Keys.GLASS_BLUR_DP] = com.example.ui.theme.LOCKED_BOTTOM_BAR_BLUR_DP
            it[Keys.GLASS_WALLPAPER_DIM] = 0.15f
            it[Keys.GLASS_RIM_INTENSITY] = 1.0f
            it[Keys.GLASS_ANTI_BANDING_GRAIN] = true
            it[Keys.GLASS_DYNAMIC_COVER_ACCENT] = false
            it[Keys.GLASS_AUTO_REDUCE_BLUR] = true
            it[Keys.ATMOSPHERE] = AtmosphereMode.VELVET.name
            it[Keys.DYNAMIC_ART] = true
            it[Keys.OFFLINE_MODE] = false
            it[Keys.VISUALIZER_STYLE] = VisualizerStyle.HALO.name
            it[Keys.EYE_LAYOUT_MODE] = "AUTO"
            it[Keys.EYE_SPIN_INTENSITY] = "SYNC"
            it[Keys.VISUALIZER_SENSITIVITY] = 1.25f
            it[Keys.VISUALIZER_BOUNCE] = 1.15f
            it[Keys.VISUALIZER_DAMPING] = 0.62f
            it[Keys.VISUALIZER_GLOW] = 1.0f
            it[Keys.EQ_ENABLED] = false
            it[Keys.ACTIVE_EQ_PRESET] = "builtin_cozy"
            it[Keys.PLAYBACK_SPEED] = 1.0f
            it[Keys.SWIPE_TO_CHANGE] = true
            it[Keys.SOUND_EFFECTS_ENABLED] = true
            it[Keys.SOUND_ON_BUTTONS] = true
            it[Keys.SOUND_ON_TABS] = true
            it[Keys.SOUND_ON_TOGGLES_SLIDERS] = true
            it[Keys.SOUND_ON_TRACK_CHANGE] = true
            it[Keys.SOUND_ON_BASS_FULL] = true
            it[Keys.HAPTICS_ENABLED] = true
            it[Keys.HAPTIC_ON_BASS_BEAT] = false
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
        val normalized = if (template.contains("duckduckgo.com", ignoreCase = true)) {
            "https://search.brave.com/search?q="
        } else {
            template
        }
        context.galaDataStore.edit { it[Keys.BROWSER_SEARCH_ENGINE] = normalized }
    }

    suspend fun setBrowserDownloadThreads(threads: Int) {
        context.galaDataStore.edit { it[Keys.BROWSER_DOWNLOAD_THREADS] = threads.coerceIn(1, 16) }
    }

    suspend fun setBrowserShieldsEnabled(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_SHIELDS_ENABLED] = enabled }
    }

    suspend fun setBrowserShieldsHostEnabled(host: String, enabled: Boolean) {
        val clean = com.example.browser.BrowserShieldsEngine.normalizeHost(host)
        if (clean.isEmpty()) return
        context.galaDataStore.edit { prefs ->
            val current = (prefs[Keys.BROWSER_SHIELDS_DISABLED_HOSTS] ?: emptySet()).toMutableSet()
            if (enabled) {
                current.remove(clean)
            } else {
                current.add(clean)
            }
            prefs[Keys.BROWSER_SHIELDS_DISABLED_HOSTS] = current
        }
    }

    suspend fun setBrowserShieldsLevel(level: com.example.browser.ShieldsLevel) {
        context.galaDataStore.edit { it[Keys.BROWSER_SHIELDS_LEVEL] = level.name }
    }

    suspend fun setBrowserSiteShieldsOverride(host: String, level: com.example.browser.ShieldsLevel?) {
        val clean = com.example.browser.BrowserShieldsEngine.normalizeHost(host)
        if (clean.isEmpty()) return
        context.galaDataStore.edit { prefs ->
            val current = com.example.browser.BrowserShieldsPolicy
                .parseSiteOverrides(prefs[Keys.BROWSER_SHIELDS_SITE_OVERRIDES])
                .toMutableMap()
            if (level == null) {
                current.remove(clean)
            } else {
                current[clean] = level
            }
            prefs[Keys.BROWSER_SHIELDS_SITE_OVERRIDES] =
                com.example.browser.BrowserShieldsPolicy.encodeSiteOverrides(current)
        }
    }

    suspend fun toggleBrowserShieldsHostAllowlist(host: String) {
        val clean = com.example.browser.BrowserShieldsEngine.normalizeHost(host)
        if (clean.isEmpty()) return
        context.galaDataStore.edit { prefs ->
            val current = (prefs[Keys.BROWSER_SHIELDS_HOST_ALLOWLIST] ?: emptySet()).toMutableSet()
            if (!current.add(clean)) current.remove(clean)
            prefs[Keys.BROWSER_SHIELDS_HOST_ALLOWLIST] = current
        }
    }

    suspend fun setBrowserBottomToolbar(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_BOTTOM_TOOLBAR] = enabled }
    }

    suspend fun setBrowserForceDarkWeb(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.BROWSER_FORCE_DARK_WEB] = enabled }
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

    suspend fun setTasteOnlineEnrichment(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.TASTE_ONLINE_ENRICH] = enabled }
    }

    suspend fun setTasteIncludeSoundCloud(enabled: Boolean) {
        context.galaDataStore.edit { it[Keys.TASTE_INCLUDE_SOUNDCLOUD] = enabled }
    }

    suspend fun setTasteHistoryPaused(paused: Boolean) {
        context.galaDataStore.edit { it[Keys.TASTE_HISTORY_PAUSED] = paused }
    }

    suspend fun setTasteDiscoveryBalance(balance: Float) {
        context.galaDataStore.edit { it[Keys.TASTE_DISCOVERY_BALANCE] = balance.coerceIn(0f, 1f) }
    }

    suspend fun toggleTasteColdStartSeed(vibe: String) {
        context.galaDataStore.edit { prefs ->
            val current = (prefs[Keys.TASTE_COLD_START_SEEDS] ?: emptySet()).toMutableSet()
            if (!current.add(vibe)) {
                current.remove(vibe)
            }
            prefs[Keys.TASTE_COLD_START_SEEDS] = current
        }
    }

    suspend fun clearTasteColdStartSeeds() {
        context.galaDataStore.edit { it.remove(Keys.TASTE_COLD_START_SEEDS) }
    }

    suspend fun setTasteColdStartSeeds(seeds: Set<String>) {
        context.galaDataStore.edit { it[Keys.TASTE_COLD_START_SEEDS] = seeds }
    }

    suspend fun setSelectedGenres(genres: Set<String>) {
        val now = System.currentTimeMillis()
        val cleaned = genres.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_SELECTED_GENRES] = cleaned
            // Remove any newly selected genre from excluded list without touching other categories
            val excluded = (prefs[Keys.TASTE_EXCLUDED_GENRES] ?: emptySet())
                .filterNot { ex -> cleaned.any { it.equals(ex, ignoreCase = true) } }
                .toSet()
            prefs[Keys.TASTE_EXCLUDED_GENRES] = excluded
            if ((prefs[Keys.TASTE_CREATED_AT_MS] ?: 0L) == 0L) {
                prefs[Keys.TASTE_CREATED_AT_MS] = now
            }
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setPreferredSubgenres(subgenres: Set<String>) {
        val now = System.currentTimeMillis()
        val cleaned = subgenres.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_PREFERRED_SUBGENRES] = cleaned
            if ((prefs[Keys.TASTE_CREATED_AT_MS] ?: 0L) == 0L) prefs[Keys.TASTE_CREATED_AT_MS] = now
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setPreferredMoods(moods: Set<String>) {
        val now = System.currentTimeMillis()
        val cleaned = moods.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_PREFERRED_MOODS] = cleaned
            if ((prefs[Keys.TASTE_CREATED_AT_MS] ?: 0L) == 0L) prefs[Keys.TASTE_CREATED_AT_MS] = now
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setPreferredLanguages(languages: Set<String>) {
        val now = System.currentTimeMillis()
        val cleaned = languages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_PREFERRED_LANGUAGES] = cleaned
            if ((prefs[Keys.TASTE_CREATED_AT_MS] ?: 0L) == 0L) prefs[Keys.TASTE_CREATED_AT_MS] = now
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setExcludedGenres(excluded: Set<String>) {
        val now = System.currentTimeMillis()
        val cleaned = excluded.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_EXCLUDED_GENRES] = cleaned
            // Remove newly excluded genres from selected genres without touching other categories
            val selected = (prefs[Keys.TASTE_SELECTED_GENRES] ?: emptySet())
                .filterNot { sel -> cleaned.any { it.equals(sel, ignoreCase = true) } }
                .toSet()
            prefs[Keys.TASTE_SELECTED_GENRES] = selected
            if ((prefs[Keys.TASTE_CREATED_AT_MS] ?: 0L) == 0L) prefs[Keys.TASTE_CREATED_AT_MS] = now
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setTastePersonalizationEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_PERSONALIZATION_ENABLED] = enabled
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setTasteRatios(selectedRatio: Float, relatedRatio: Float, discoveryRatio: Float) {
        val s = selectedRatio.coerceIn(0f, 1f)
        val r = relatedRatio.coerceIn(0f, 1f)
        val d = discoveryRatio.coerceIn(0f, 1f)
        val total = (s + r + d).takeIf { it > 0.001f } ?: 1f
        val now = System.currentTimeMillis()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_SELECTED_GENRE_RATIO] = s / total
            prefs[Keys.TASTE_RELATED_BEHAVIOR_RATIO] = r / total
            prefs[Keys.TASTE_DISCOVERY_RATIO] = d / total
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun importTastePrefs(imported: com.example.engine.taste.TastePrefs) {
        val now = System.currentTimeMillis()
        context.galaDataStore.edit { prefs ->
            prefs[Keys.TASTE_SELECTED_GENRES] = imported.selectedGenres
            prefs[Keys.TASTE_PREFERRED_SUBGENRES] = imported.preferredSubgenres
            prefs[Keys.TASTE_PREFERRED_MOODS] = imported.preferredMoods
            prefs[Keys.TASTE_PREFERRED_LANGUAGES] = imported.preferredLanguages
            prefs[Keys.TASTE_EXCLUDED_GENRES] = imported.excludedGenres
            prefs[Keys.TASTE_PERSONALIZATION_ENABLED] = imported.personalizationEnabled
            prefs[Keys.TASTE_HISTORY_PAUSED] = imported.historyPaused
            prefs[Keys.TASTE_SELECTED_GENRE_RATIO] = imported.selectedGenreRatio.coerceIn(0f, 1f)
            prefs[Keys.TASTE_RELATED_BEHAVIOR_RATIO] = imported.relatedBehaviorRatio.coerceIn(0f, 1f)
            prefs[Keys.TASTE_DISCOVERY_RATIO] = imported.discoveryRatio.coerceIn(0f, 1f)
            val created = if (imported.tasteCreatedAtMs > 0L) imported.tasteCreatedAtMs else now
            prefs[Keys.TASTE_CREATED_AT_MS] = created
            prefs[Keys.TASTE_UPDATED_AT_MS] = now
        }
    }

    suspend fun setVideoQualityPreference(quality: com.example.playback.VideoQualityPreference) {
        context.galaDataStore.edit { it[Keys.VIDEO_QUALITY_PREFERENCE] = quality.name }
    }

    suspend fun setAudioQualityPreference(quality: com.example.playback.AudioQualityPreference) {
        context.galaDataStore.edit { it[Keys.AUDIO_QUALITY_PREFERENCE] = quality.name }
    }

    suspend fun setOfflineMediaCacheMaxMb(maxMb: Int) {
        context.galaDataStore.edit { it[Keys.OFFLINE_MEDIA_CACHE_MAX_MB] = maxMb.coerceIn(100, 4096) }
    }

    suspend fun setPortraitQuickActionsCsv(csv: String) {
        context.galaDataStore.edit { it[Keys.PORTRAIT_QUICK_ACTIONS] = csv }
    }

    suspend fun setEarbudSingleTapAction(action: com.example.playback.EarbudTapAction) {
        context.galaDataStore.edit { it[Keys.EARBUD_SINGLE_TAP] = action.name }
    }

    suspend fun setEarbudDoubleTapAction(action: com.example.playback.EarbudTapAction) {
        context.galaDataStore.edit { it[Keys.EARBUD_DOUBLE_TAP] = action.name }
    }

    suspend fun setEarbudTripleTapAction(action: com.example.playback.EarbudTapAction) {
        context.galaDataStore.edit { it[Keys.EARBUD_TRIPLE_TAP] = action.name }
    }

    suspend fun setHomeSeed(title: String, artist: String, query: String, videoId: String = "") {
        context.galaDataStore.edit {
            it[Keys.HOME_SEED_TITLE] = title.trim()
            it[Keys.HOME_SEED_ARTIST] = artist.trim()
            it[Keys.HOME_SEED_QUERY] = query.trim()
            it[Keys.HOME_SEED_VIDEO_ID] = videoId.trim()
        }
    }

    suspend fun clearHomeSeed() {
        context.galaDataStore.edit {
            it.remove(Keys.HOME_SEED_TITLE)
            it.remove(Keys.HOME_SEED_ARTIST)
            it.remove(Keys.HOME_SEED_QUERY)
            it.remove(Keys.HOME_SEED_VIDEO_ID)
        }
    }
}
