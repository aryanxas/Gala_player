package com.example.engine.taste

import com.example.data.local.TrackEntity
import com.example.model.MoodTag
import java.util.Calendar

enum class TimeBucket(val displayName: String, val subtitle: String) {
    MORNING("Morning", "5 AM – 11 AM"),
    AFTERNOON("Afternoon", "12 PM – 4 PM"),
    EVENING("Evening", "5 PM – 9 PM"),
    LATE_NIGHT("Late Night", "10 PM – 4 AM");

    companion object {
        fun fromHour(hourOfDay: Int): TimeBucket = when (hourOfDay) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> LATE_NIGHT
        }

        fun current(): TimeBucket {
            val cal = Calendar.getInstance()
            return fromHour(cal.get(Calendar.HOUR_OF_DAY))
        }

        fun isWeekendNow(): Boolean {
            val day = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
            return day == Calendar.SATURDAY || day == Calendar.SUNDAY
        }
    }
}

enum class TasteSourceContext(val key: String) {
    MIX("mix"),
    DIAL("dial"),
    SEARCH("search"),
    RADIO("radio"),
    LIBRARY("library"),
    SOUNDCLOUD("soundcloud")
}

data class TastePrefs(
    val onlineEnrichmentEnabled: Boolean = true,
    val includeSoundCloudInTaste: Boolean = true,
    val historyPaused: Boolean = false,
    /** Discovery balance (legacy 0..1 slider compatibility) */
    val discoveryBalance: Float = 0.10f,
    val coldStartSeeds: Set<String> = emptySet(),
    val selectedGenres: Set<String> = emptySet(),
    val preferredSubgenres: Set<String> = emptySet(),
    val preferredMoods: Set<String> = emptySet(),
    val preferredLanguages: Set<String> = emptySet(),
    val excludedGenres: Set<String> = emptySet(),
    val personalizationEnabled: Boolean = true,
    val selectedGenreRatio: Float = 0.70f,
    val relatedBehaviorRatio: Float = 0.20f,
    val discoveryRatio: Float = 0.10f,
    val tasteCreatedAtMs: Long = 0L,
    val tasteUpdatedAtMs: Long = 0L
)

data class TrackTasteMeta(
    val trackKey: String,
    val primaryGenre: String,
    val subGenres: List<String> = emptyList(),
    val moodTags: List<String> = emptyList(),
    val energyHint: Float = 0.5f,
    val year: Int? = null,
    val manualOverride: Boolean = false,
    val enrichedSource: String = "local_heuristic",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class TastePlayEvent(
    val id: String,
    val trackKey: String,
    val artist: String,
    val genre: String,
    val sourceType: String, // "local" | "soundcloud"
    val timestampMs: Long,
    val timeBucket: String,
    val isWeekend: Boolean,
    val playedPercent: Float,
    val isCompletion: Boolean,
    val isEarlySkip: Boolean,
    val wasReplay24h: Boolean,
    val sourceContext: String
)

data class TrackFeedback(
    val trackKey: String,
    val artist: String = "",
    val genre: String = "",
    val isLiked: Boolean = false,
    val playlistAddCount: Int = 0,
    val searchPlayCount: Int = 0,
    val notInterested: Boolean = false,
    val skipCount: Int = 0,
    val completionCount: Int = 0,
    val lastPlayedMs: Long = 0L,
    val lastSkippedMs: Long = 0L
)

data class TasteMixShelf(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<TrackEntity>
)

data class TasteFeedSnapshot(
    val timeBucket: TimeBucket = TimeBucket.current(),
    val isColdStart: Boolean = true,
    val totalCompletedPlays: Int = 0,
    val totalEvents: Int = 0,
    val detectedGenres: List<String> = emptyList(),
    val topGenreCounts: Map<String, Int> = emptyMap(),
    val quickPicks: List<TrackEntity> = emptyList(),
    val forgottenFavorites: List<TrackEntity> = emptyList(),
    val freshDiscovery: List<TrackEntity> = emptyList(),
    val autoMixes: List<TasteMixShelf> = emptyList(),
    val computedAtMs: Long = System.currentTimeMillis()
)

object TasteColdStartVibes {
    val PRESET_VIBES: List<String> = listOf(
        "Phonk",
        "Funk",
        "Slowed & Reverb",
        "Lo-Fi",
        "Hip-Hop / Rap",
        "Pop",
        "EDM / Electronic",
        "Rock",
        "Ambient",
        "Acoustic",
        "Bollywood",
        "Punjabi",
        "R&B / Soul",
        "Workout / Hype"
    )

    fun moodForGenre(genre: String): MoodTag = when (genre) {
        "Lo-Fi", "Ambient", "Acoustic", "Classical", "Ghazal", "Slowed & Reverb" -> MoodTag.CHILL
        "Phonk", "Workout / Hype", "EDM / Electronic", "Remix / Club" -> MoodTag.ENERGETIC
        "Funk", "Synthwave", "Rock" -> MoodTag.INTENSE
        "Bollywood", "Pop", "R&B / Soul", "Punjabi" -> MoodTag.WARM
        "Hip-Hop / Rap", "Indie" -> MoodTag.FOCUSED
        else -> MoodTag.UNANALYZED
    }
}
