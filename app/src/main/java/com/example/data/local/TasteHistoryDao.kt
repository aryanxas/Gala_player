package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TasteHistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: ListeningHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<ListeningHistoryEntity>)

    @Query(
        """
        SELECT * FROM listening_history
        WHERE eventType IN ('STARTED', 'PLAYED_THRESHOLD', 'COMPLETED')
        ORDER BY timestampMs DESC
        LIMIT :limit
        """
    )
    fun observeRecentPlayed(limit: Int = 60): Flow<List<ListeningHistoryEntity>>

    @Query(
        """
        SELECT * FROM listening_history
        WHERE eventType IN ('STARTED', 'PLAYED_THRESHOLD', 'COMPLETED')
        ORDER BY timestampMs DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentPlayedOnce(limit: Int = 60): List<ListeningHistoryEntity>

    @Query("SELECT * FROM listening_history ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getAllEventsOnce(limit: Int = 200): List<ListeningHistoryEntity>

    @Query(
        """
        DELETE FROM listening_history
        WHERE id NOT IN (
            SELECT id FROM listening_history ORDER BY timestampMs DESC LIMIT :keepCount
        )
        """
    )
    suspend fun pruneOldEvents(keepCount: Int = 600)

    @Query("DELETE FROM listening_history WHERE trackKey = :trackKey")
    suspend fun deleteEventsForTrack(trackKey: String)

    @Query("DELETE FROM listening_history")
    suspend fun clearAllHistory()

    // --- Track Signals ---

    @Query("SELECT * FROM track_signals WHERE trackKey = :trackKey LIMIT 1")
    suspend fun getSignal(trackKey: String): TrackSignalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSignal(signal: TrackSignalEntity)

    @Query("SELECT * FROM track_signals ORDER BY lastPlayedMs DESC LIMIT :limit")
    suspend fun getTopSignalsOnce(limit: Int = 250): List<TrackSignalEntity>

    @Query("SELECT * FROM track_signals WHERE isFavorite = 1 ORDER BY lastPlayedMs DESC")
    suspend fun getFavoriteSignalsOnce(): List<TrackSignalEntity>

    @Query("SELECT * FROM track_signals WHERE isExcluded = 1")
    suspend fun getExcludedSignalsOnce(): List<TrackSignalEntity>

    @Query("SELECT * FROM track_signals ORDER BY playCount DESC, lastPlayedMs DESC LIMIT :limit")
    fun observeTrackSignals(limit: Int = 150): Flow<List<TrackSignalEntity>>

    @Query("UPDATE track_signals SET isExcluded = :excluded WHERE trackKey = :trackKey")
    suspend fun setTrackExcluded(trackKey: String, excluded: Boolean)

    @Query("DELETE FROM track_signals WHERE trackKey = :trackKey")
    suspend fun deleteSignal(trackKey: String)

    @Query("DELETE FROM track_signals")
    suspend fun clearAllSignals()

    // --- Genre Affinity ---

    @Query("SELECT * FROM genre_affinity WHERE genre = :genre LIMIT 1")
    suspend fun getGenreAffinity(genre: String): GenreAffinityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGenreAffinity(affinity: GenreAffinityEntity)

    @Query("SELECT * FROM genre_affinity ORDER BY isExplicitlySelected DESC, score DESC LIMIT :limit")
    suspend fun getTopGenresOnce(limit: Int = 30): List<GenreAffinityEntity>

    @Query("SELECT * FROM genre_affinity ORDER BY isExplicitlySelected DESC, score DESC")
    fun observeGenreAffinities(): Flow<List<GenreAffinityEntity>>

    @Query("DELETE FROM genre_affinity WHERE isExplicitlySelected = 0")
    suspend fun clearLearnedGenresOnly()

    @Query("DELETE FROM genre_affinity")
    suspend fun clearAllGenreAffinities()
}
