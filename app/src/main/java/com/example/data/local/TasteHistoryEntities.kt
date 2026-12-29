package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Structured local listening and recommendation event log.
 * Stores ONLY stable track identifiers (e.g. `yt:<videoId>` or canonical page URL)
 * and display metadata — never temporary/expired streaming CDN URLs.
 */
@Entity(
    tableName = "listening_history",
    indices = [
        Index(value = ["trackKey"]),
        Index(value = ["timestampMs"]),
        Index(value = ["genre"]),
        Index(value = ["artist"]),
        Index(value = ["eventType", "timestampMs"])
    ]
)
data class ListeningHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackKey: String,
    val pageUrl: String,
    val videoId: String = "",
    val title: String,
    val artist: String,
    val artworkUrl: String = "",
    val genre: String = "",
    val durationSeconds: Long = 0L,
    /** STARTED | PLAYED_THRESHOLD | COMPLETED | SKIPPED | FAVORITED | UNFAVORITED | PLAYLIST_ADD | GENRE_SELECTED | GENRE_REMOVED */
    val eventType: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Aggregated per-track recommendation signal table used for fast O(1) indexed lookup
 * during ranking, deduplication, skip decay, favorites, and exclusion checks.
 */
@Entity(
    tableName = "track_signals",
    indices = [
        Index(value = ["genre"]),
        Index(value = ["artist"]),
        Index(value = ["lastPlayedMs"]),
        Index(value = ["isFavorite"]),
        Index(value = ["isExcluded"])
    ]
)
data class TrackSignalEntity(
    @PrimaryKey val trackKey: String,
    val pageUrl: String,
    val videoId: String = "",
    val title: String,
    val artist: String,
    val artworkUrl: String = "",
    val genre: String = "",
    val durationSeconds: Long = 0L,
    val playCount: Int = 0,
    val completionCount: Int = 0,
    val skipCount: Int = 0,
    val playlistAddCount: Int = 0,
    val isFavorite: Boolean = false,
    val isExcluded: Boolean = false,
    val lastPlayedMs: Long = 0L,
    val lastSkippedMs: Long = 0L
)

/**
 * Per-genre learned affinity score (separate from explicit onboarding genre selection,
 * which always takes higher priority in the recommendation engine).
 */
@Entity(
    tableName = "genre_affinity",
    indices = [
        Index(value = ["score"]),
        Index(value = ["isExplicitlySelected"])
    ]
)
data class GenreAffinityEntity(
    @PrimaryKey val genre: String,
    val playCount: Int = 0,
    val skipCount: Int = 0,
    val isExplicitlySelected: Boolean = false,
    val score: Float = 0f,
    val lastUpdatedMs: Long = System.currentTimeMillis()
)
