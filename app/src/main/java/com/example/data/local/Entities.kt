package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.AnalysisStatus
import com.example.model.LyricsSource
import com.example.model.MoodTag
import com.example.model.SmartPlaylistRule

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["bpm"]),
        Index(value = ["energy"]),
        Index(value = ["dateAddedMs"]),
        Index(value = ["playCount"]),
        Index(value = ["contentUri"], unique = false)
    ]
)
data class TrackEntity(
    @PrimaryKey val fingerprint: String,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long = -1L,
    val folderName: String = "Internal Storage",
    val displayName: String = "",
    val durationMs: Long = 0L,
    val mimeType: String = "audio/*",
    val formatBadge: String = "AUDIO",
    val bitrateBps: Int = 0,
    val sampleRateHz: Int = 0,
    val sizeBytes: Long = 0L,
    val dateAddedMs: Long = System.currentTimeMillis(),
    val playCount: Int = 0,
    val lastPlayedMs: Long = 0L,
    val isFavorite: Boolean = false,
    val bpm: Int? = null,
    val energy: Float? = null,
    val mood: String = MoodTag.UNANALYZED.name,
    val spectralBrightness: Float? = null,
    val analysisStatus: String = AnalysisStatus.PENDING.name
) {
    val moodTag: MoodTag get() = MoodTag.fromName(mood)
    val analysisState: AnalysisStatus
        get() = AnalysisStatus.entries.firstOrNull { it.name == analysisStatus } ?: AnalysisStatus.PENDING
}

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackFingerprint: String,
    val rawLrc: String,
    val offsetMs: Long = 0L,
    val source: String = LyricsSource.MANUAL.name,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val isSmart: Boolean = false,
    val minBpm: Int = 60,
    val maxBpm: Int = 200,
    val minEnergy: Float = 0f,
    val maxEnergy: Float = 1f,
    val moodCsv: String = "",
    val formatFilter: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toRule(): SmartPlaylistRule = SmartPlaylistRule(
        minBpm = minBpm,
        maxBpm = maxBpm,
        minEnergy = minEnergy,
        maxEnergy = maxEnergy,
        moods = moodCsv.split(',')
            .mapNotNull { token ->
                val trimmed = token.trim()
                if (trimmed.isEmpty()) null else MoodTag.fromName(trimmed).takeIf { it != MoodTag.UNANALYZED }
            }
            .toSet(),
        formatFilter = formatFilter
    )
}

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackFingerprint"],
    indices = [Index(value = ["playlistId", "position"])]
)
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val trackFingerprint: String,
    val position: Int = 0
)

@Entity(tableName = "eq_presets")
data class EqPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    /** Comma-separated normalized band levels in range -1500..1500 mB mapped across 5 reference bands */
    val bandLevelsCsv: String = "0,0,0,0,0",
    /** Bass boost strength 0..1000 */
    val bassBoostStrength: Int = 0,
    /** Virtualizer strength 0..1000 */
    val virtualizerStrength: Int = 0,
    /** Android PresetReverb preset ID (0 = NONE) */
    val reverbPreset: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun parsedLevels(): List<Int> = bandLevelsCsv.split(',')
        .mapNotNull { it.trim().toIntOrNull() }
        .ifEmpty { listOf(0, 0, 0, 0, 0) }
}
