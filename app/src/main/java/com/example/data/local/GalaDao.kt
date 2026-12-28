package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GalaDao {
    // --- Tracks ---
    @Query("SELECT * FROM tracks ORDER BY dateAddedMs DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY dateAddedMs DESC")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun getTrack(fingerprint: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE fingerprint = :fingerprint LIMIT 1")
    fun observeTrack(fingerprint: String): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE analysisStatus = 'PENDING' ORDER BY dateAddedMs DESC")
    suspend fun getPendingAnalysisTracks(): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE fingerprint = :fingerprint")
    suspend fun deleteTrack(fingerprint: String)

    @Query("SELECT fingerprint FROM tracks")
    suspend fun getAllTrackFingerprints(): List<String>

    @Query("DELETE FROM tracks WHERE fingerprint IN (:fingerprints)")
    suspend fun deleteTracksByFingerprints(fingerprints: List<String>)

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE fingerprint = :fingerprint")
    suspend fun setFavorite(fingerprint: String, favorite: Boolean)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedMs = :timestamp WHERE fingerprint = :fingerprint")
    suspend fun recordPlay(fingerprint: String, timestamp: Long = System.currentTimeMillis())

    @Query(
        "UPDATE tracks SET bpm = :bpm, energy = :energy, mood = :mood, spectralBrightness = :brightness, analysisStatus = :status WHERE fingerprint = :fingerprint"
    )
    suspend fun updateAnalysis(
        fingerprint: String,
        bpm: Int?,
        energy: Float?,
        mood: String,
        brightness: Float?,
        status: String
    )

    // --- Lyrics ---
    @Query("SELECT * FROM lyrics WHERE trackFingerprint = :fingerprint LIMIT 1")
    fun observeLyrics(fingerprint: String): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyrics WHERE trackFingerprint = :fingerprint LIMIT 1")
    suspend fun getLyricsOnce(fingerprint: String): LyricsEntity?

    @Query("SELECT * FROM lyrics")
    suspend fun getAllLyricsOnce(): List<LyricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(entity: LyricsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllLyrics(entities: List<LyricsEntity>)

    @Query("UPDATE lyrics SET offsetMs = :offsetMs, updatedAtMs = :updatedAt WHERE trackFingerprint = :fingerprint")
    suspend fun updateLyricsOffset(fingerprint: String, offsetMs: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM lyrics WHERE trackFingerprint = :fingerprint")
    suspend fun deleteLyrics(fingerprint: String)

    // --- Playlists ---
    @Query("SELECT * FROM playlists ORDER BY isSmart DESC, updatedAtMs DESC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: String)

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    fun observeAllPlaylistCrossRefs(): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    suspend fun getAllPlaylistCrossRefsOnce(): List<PlaylistTrackCrossRef>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistCrossRefsOnce(playlistId: String): List<PlaylistTrackCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistCrossRef(ref: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistCrossRefs(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackFingerprint = :trackFingerprint")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackFingerprint: String)

    @Transaction
    suspend fun deletePlaylistWithTracks(playlistId: String) {
        clearPlaylistTracks(playlistId)
        deletePlaylistById(playlistId)
    }

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: String, orderedFingerprints: List<String>) {
        clearPlaylistTracks(playlistId)
        val refs = orderedFingerprints.mapIndexed { index, fp ->
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackFingerprint = fp,
                position = index
            )
        }
        if (refs.isNotEmpty()) {
            upsertPlaylistCrossRefs(refs)
        }
    }

    // --- Equalizer Presets ---
    @Query("SELECT * FROM eq_presets ORDER BY isBuiltIn DESC, name ASC")
    fun observeAllEqPresets(): Flow<List<EqPresetEntity>>

    @Query("SELECT * FROM eq_presets")
    suspend fun getAllEqPresetsOnce(): List<EqPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEqPreset(preset: EqPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEqPresets(presets: List<EqPresetEntity>)

    @Update
    suspend fun updateEqPreset(preset: EqPresetEntity)

    @Query("DELETE FROM eq_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomEqPreset(id: String)
}
