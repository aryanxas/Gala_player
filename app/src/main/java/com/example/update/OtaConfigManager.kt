package com.example.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class OtaConfig(
    val configVersion: Int = 1,
    val updateRepoSlug: String = "aryanxas/Gala_player",
    val includePrereleases: Boolean = false,
    val minSupportedVersion: String = "1.0",
    val recommendedVersion: String = "",
    val youtubeRegionCode: String = "IN",
    val lrclibEnabled: Boolean = true,
    val announcement: String = "",
    val lastSyncedMs: Long = 0L
)

/**
 * Fetches dynamic runtime configuration (gala_config.json) silently over HTTPS from GitHub
 * and caches it locally in SharedPreferences so behavior updates apply OTA without requiring
 * a manual APK reinstall. Never blocks the app or executes dynamic code (Play Policy compliant).
 */
object OtaConfigManager {

    private const val PREFS_NAME = "gala_ota_config"
    private const val KEY_JSON = "cached_config_json"
    private const val KEY_SYNCED_MS = "last_synced_ms"
    private const val CONFIG_FILE_NAME = "gala_config.json"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val _config = MutableStateFlow(OtaConfig())
    val config: StateFlow<OtaConfig> = _config.asStateFlow()

    val current: OtaConfig
        get() = _config.value

    private val regionRegex = Regex("^[A-Z]{2}$")

    fun loadCached(context: Context): OtaConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null).orEmpty()
        val syncedMs = prefs.getLong(KEY_SYNCED_MS, 0L)
        if (raw.isNotBlank()) {
            val parsed = parseConfig(raw, syncedMs)
            if (parsed != null) {
                _config.value = parsed
                return parsed
            }
        }
        return _config.value
    }

    suspend fun refreshSilently(
        context: Context,
        repoSlug: String
    ): OtaConfig = withContext(Dispatchers.IO) {
        val slug = AppUpdateManager.normalizeRepoSlug(repoSlug)
            .takeIf { AppUpdateManager.isValidRepoSlug(it) }
            ?: _config.value.updateRepoSlug

        val branches = listOf("main", "master")
        for (branch in branches) {
            val url = "https://raw.githubusercontent.com/$slug/$branch/$CONFIG_FILE_NAME"
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val now = System.currentTimeMillis()
                        val parsed = parseConfig(body, now)
                        if (parsed != null) {
                            _config.value = parsed
                            context.applicationContext
                                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(KEY_JSON, body)
                                .putLong(KEY_SYNCED_MS, now)
                                .apply()
                            return@withContext parsed
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent fallback to cached config — never block or alarm the user
            }
        }
        _config.value
    }

    private fun parseConfig(rawJson: String, syncedMs: Long): OtaConfig? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val rawSlug = obj.optString("updateRepoSlug", "aryanxas/Gala_player").trim()
            val safeSlug = if (AppUpdateManager.isValidRepoSlug(rawSlug)) {
                AppUpdateManager.normalizeRepoSlug(rawSlug)
            } else {
                "aryanxas/Gala_player"
            }
            val rawRegion = obj.optString("youtubeRegionCode", "IN").trim().uppercase()
            val safeRegion = if (regionRegex.matches(rawRegion)) rawRegion else "IN"

            OtaConfig(
                configVersion = obj.optInt("configVersion", 1).coerceAtLeast(1),
                updateRepoSlug = safeSlug,
                includePrereleases = obj.optBoolean("includePrereleases", false),
                minSupportedVersion = obj.optString("minSupportedVersion", "1.0").trim().ifBlank { "1.0" },
                recommendedVersion = obj.optString("recommendedVersion", "").trim(),
                youtubeRegionCode = safeRegion,
                lrclibEnabled = obj.optBoolean("lrclibEnabled", true),
                announcement = obj.optString("announcement", "").trim().take(220),
                lastSyncedMs = syncedMs
            )
        }.getOrNull()
    }
}
