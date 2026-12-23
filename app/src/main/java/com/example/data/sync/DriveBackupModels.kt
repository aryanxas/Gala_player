package com.example.data.sync

import com.example.data.local.EqPresetEntity
import com.example.data.local.LyricsEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.preferences.GalaPreferences
import com.example.model.AtmosphereMode
import com.example.model.VisualizerStyle
import org.json.JSONArray
import org.json.JSONObject

data class BackupPreview(
    val exportedAtMs: Long,
    val schemaVersion: Int,
    val trackTagsCount: Int,
    val lyricsCount: Int,
    val playlistsCount: Int,
    val customEqPresetsCount: Int,
    val rawJson: String
)

object DriveBackupSerializer {
    const val CURRENT_SCHEMA_VERSION = 1
    const val BACKUP_FILE_NAME = "gala_player_backup.json"

    fun encode(
        tracks: List<TrackEntity>,
        lyrics: List<LyricsEntity>,
        playlists: List<PlaylistEntity>,
        crossRefs: List<PlaylistTrackCrossRef>,
        presets: List<EqPresetEntity>,
        prefs: GalaPreferences
    ): String {
        val root = JSONObject().apply {
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("app", "Gala Player")

            put("preferences", JSONObject().apply {
                put("atmosphereMode", prefs.atmosphereMode.name)
                put("dynamicArtEnabled", prefs.dynamicArtEnabled)
                put("visualizerStyle", prefs.visualizerStyle.name)
                put("visualizerSensitivity", prefs.visualizerSensitivity.toDouble())
                put("activeEqPresetId", prefs.activeEqPresetId)
                put("eqEnabled", prefs.eqEnabled)
            })

            val trackMetaArray = JSONArray()
            tracks.forEach { t ->
                if (t.bpm != null || t.isFavorite || t.playCount > 0) {
                    trackMetaArray.put(JSONObject().apply {
                        put("fingerprint", t.fingerprint)
                        t.bpm?.let { put("bpm", it) }
                        t.energy?.let { put("energy", it.toDouble()) }
                        put("mood", t.mood)
                        t.spectralBrightness?.let { put("spectralBrightness", it.toDouble()) }
                        put("analysisStatus", t.analysisStatus)
                        put("isFavorite", t.isFavorite)
                        put("playCount", t.playCount)
                        put("lastPlayedMs", t.lastPlayedMs)
                    })
                }
            }
            put("trackMeta", trackMetaArray)

            val lyricsArray = JSONArray()
            lyrics.forEach { l ->
                lyricsArray.put(JSONObject().apply {
                    put("trackFingerprint", l.trackFingerprint)
                    put("rawLrc", l.rawLrc)
                    put("offsetMs", l.offsetMs)
                    put("source", l.source)
                    put("updatedAtMs", l.updatedAtMs)
                })
            }
            put("lyrics", lyricsArray)

            val playlistsArray = JSONArray()
            playlists.forEach { p ->
                playlistsArray.put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("isSmart", p.isSmart)
                    put("minBpm", p.minBpm)
                    put("maxBpm", p.maxBpm)
                    put("minEnergy", p.minEnergy.toDouble())
                    put("maxEnergy", p.maxEnergy.toDouble())
                    put("moodCsv", p.moodCsv)
                    put("formatFilter", p.formatFilter)
                    put("createdAtMs", p.createdAtMs)
                    put("updatedAtMs", p.updatedAtMs)
                })
            }
            put("playlists", playlistsArray)

            val refsArray = JSONArray()
            crossRefs.forEach { r ->
                refsArray.put(JSONObject().apply {
                    put("playlistId", r.playlistId)
                    put("trackFingerprint", r.trackFingerprint)
                    put("position", r.position)
                })
            }
            put("playlistTracks", refsArray)

            val presetsArray = JSONArray()
            presets.filter { !it.isBuiltIn }.forEach { eq ->
                presetsArray.put(JSONObject().apply {
                    put("id", eq.id)
                    put("name", eq.name)
                    put("bandLevelsCsv", eq.bandLevelsCsv)
                    put("bassBoostStrength", eq.bassBoostStrength)
                    put("virtualizerStrength", eq.virtualizerStrength)
                    put("reverbPreset", eq.reverbPreset)
                    put("updatedAtMs", eq.updatedAtMs)
                })
            }
            put("customEqPresets", presetsArray)
        }
        return root.toString(2)
    }

    fun inspect(rawJson: String): BackupPreview? = runCatching {
        val root = JSONObject(rawJson)
        val version = root.optInt("schemaVersion", 0)
        if (version <= 0 || version > CURRENT_SCHEMA_VERSION + 2) return null
        BackupPreview(
            exportedAtMs = root.optLong("exportedAtMs", 0L),
            schemaVersion = version,
            trackTagsCount = root.optJSONArray("trackMeta")?.length() ?: 0,
            lyricsCount = root.optJSONArray("lyrics")?.length() ?: 0,
            playlistsCount = root.optJSONArray("playlists")?.length() ?: 0,
            customEqPresetsCount = root.optJSONArray("customEqPresets")?.length() ?: 0,
            rawJson = rawJson
        )
    }.getOrNull()

    data class DecodedSnapshot(
        val trackMeta: List<TrackMetaPatch>,
        val lyrics: List<LyricsEntity>,
        val playlists: List<PlaylistEntity>,
        val playlistTracks: List<PlaylistTrackCrossRef>,
        val customEqPresets: List<EqPresetEntity>,
        val atmosphereMode: AtmosphereMode?,
        val dynamicArtEnabled: Boolean?,
        val visualizerStyle: VisualizerStyle?,
        val visualizerSensitivity: Float?,
        val activeEqPresetId: String?,
        val eqEnabled: Boolean?
    )

    data class TrackMetaPatch(
        val fingerprint: String,
        val bpm: Int?,
        val energy: Float?,
        val mood: String,
        val spectralBrightness: Float?,
        val analysisStatus: String,
        val isFavorite: Boolean,
        val playCount: Int,
        val lastPlayedMs: Long
    )

    fun decode(rawJson: String): DecodedSnapshot? = runCatching {
        val root = JSONObject(rawJson)
        val prefsObj = root.optJSONObject("preferences")
        val metaArr = root.optJSONArray("trackMeta") ?: JSONArray()
        val trackMeta = buildList {
            for (i in 0 until metaArr.length()) {
                val o = metaArr.getJSONObject(i)
                add(
                    TrackMetaPatch(
                        fingerprint = o.getString("fingerprint"),
                        bpm = if (o.has("bpm")) o.getInt("bpm") else null,
                        energy = if (o.has("energy")) o.getDouble("energy").toFloat() else null,
                        mood = o.optString("mood", "UNANALYZED"),
                        spectralBrightness = if (o.has("spectralBrightness")) o.getDouble("spectralBrightness").toFloat() else null,
                        analysisStatus = o.optString("analysisStatus", "PENDING"),
                        isFavorite = o.optBoolean("isFavorite", false),
                        playCount = o.optInt("playCount", 0),
                        lastPlayedMs = o.optLong("lastPlayedMs", 0L)
                    )
                )
            }
        }

        val lyricsArr = root.optJSONArray("lyrics") ?: JSONArray()
        val lyrics = buildList {
            for (i in 0 until lyricsArr.length()) {
                val o = lyricsArr.getJSONObject(i)
                add(
                    LyricsEntity(
                        trackFingerprint = o.getString("trackFingerprint"),
                        rawLrc = o.getString("rawLrc"),
                        offsetMs = o.optLong("offsetMs", 0L),
                        source = o.optString("source", "MANUAL"),
                        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        }

        val playlistsArr = root.optJSONArray("playlists") ?: JSONArray()
        val playlists = buildList {
            for (i in 0 until playlistsArr.length()) {
                val o = playlistsArr.getJSONObject(i)
                add(
                    PlaylistEntity(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        description = o.optString("description", ""),
                        isSmart = o.optBoolean("isSmart", false),
                        minBpm = o.optInt("minBpm", 60),
                        maxBpm = o.optInt("maxBpm", 200),
                        minEnergy = o.optDouble("minEnergy", 0.0).toFloat(),
                        maxEnergy = o.optDouble("maxEnergy", 1.0).toFloat(),
                        moodCsv = o.optString("moodCsv", ""),
                        formatFilter = o.optString("formatFilter", ""),
                        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        }

        val refsArr = root.optJSONArray("playlistTracks") ?: JSONArray()
        val refs = buildList {
            for (i in 0 until refsArr.length()) {
                val o = refsArr.getJSONObject(i)
                add(
                    PlaylistTrackCrossRef(
                        playlistId = o.getString("playlistId"),
                        trackFingerprint = o.getString("trackFingerprint"),
                        position = o.optInt("position", i)
                    )
                )
            }
        }

        val eqArr = root.optJSONArray("customEqPresets") ?: JSONArray()
        val eqPresets = buildList {
            for (i in 0 until eqArr.length()) {
                val o = eqArr.getJSONObject(i)
                add(
                    EqPresetEntity(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        isBuiltIn = false,
                        bandLevelsCsv = o.optString("bandLevelsCsv", "0,0,0,0,0"),
                        bassBoostStrength = o.optInt("bassBoostStrength", 0),
                        virtualizerStrength = o.optInt("virtualizerStrength", 0),
                        reverbPreset = o.optInt("reverbPreset", 0),
                        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        }

        DecodedSnapshot(
            trackMeta = trackMeta,
            lyrics = lyrics,
            playlists = playlists,
            playlistTracks = refs,
            customEqPresets = eqPresets,
            atmosphereMode = prefsObj?.optString("atmosphereMode")?.let { name ->
                AtmosphereMode.entries.firstOrNull { it.name == name }
            },
            dynamicArtEnabled = prefsObj?.let { if (it.has("dynamicArtEnabled")) it.optBoolean("dynamicArtEnabled") else null },
            visualizerStyle = prefsObj?.optString("visualizerStyle")?.let { name ->
                VisualizerStyle.entries.firstOrNull { it.name == name }
            },
            visualizerSensitivity = prefsObj?.let { if (it.has("visualizerSensitivity")) it.optDouble("visualizerSensitivity").toFloat() else null },
            activeEqPresetId = prefsObj?.optString("activeEqPresetId")?.takeIf { it.isNotBlank() },
            eqEnabled = prefsObj?.let { if (it.has("eqEnabled")) it.optBoolean("eqEnabled") else null }
        )
    }.getOrNull()
}
