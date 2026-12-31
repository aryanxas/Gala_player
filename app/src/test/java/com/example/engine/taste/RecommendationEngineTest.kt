package com.example.engine.taste

import com.example.online.OnlineService
import com.example.online.OnlineTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecommendationEngineTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Artist $id",
        genre: String = "",
        views: Long = 10_000L,
        url: String = "https://music.youtube.com/watch?v=$id"
    ) = OnlineTrack(
        title = title,
        artist = artist,
        pageUrl = url,
        durationSeconds = 180L,
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        service = OnlineService.YOUTUBE_MUSIC,
        viewCount = views,
        genre = genre,
        resolvedVideoId = id
    )

    @Test
    fun parentGenreMatchesChildAliases() {
        assertTrue(MusicGenreCatalog.matchesAnyGenre("MONTAGEM SUPERSONIC", setOf("Phonk")))
        assertTrue(MusicGenreCatalog.matchesAnyGenre("Drift Phonk Cowbell", setOf("Phonk")))
        assertTrue(MusicGenreCatalog.matchesAnyGenre("Funk Automotivo BR", setOf("Brazilian Phonk")))
        assertFalse(MusicGenreCatalog.matchesAnyGenre("Acoustic Piano Nocturne", setOf("Phonk")))
    }

    @Test
    fun explicitSelectedGenreOutranksInferredInterest() {
        val phonkTrack = track("vidPhonk001", "Dark Drift Phonk", artist = "Kordhell")
        val popTrack = track("vidPop00001", "Summer Pop Anthem", artist = "Pop Star", genre = "Pop")
        val signals = RecommendationSignals(
            selectedGenres = setOf("Phonk"),
            learnedGenreScores = mapOf("Pop" to 2.0f),
            personalizationEnabled = true
        )

        val ranked = RecommendationEngine.scoreAndRankBalanced(
            candidates = listOf(popTrack, phonkTrack),
            signals = signals,
            limit = 2
        )

        assertEquals(2, ranked.size)
        assertEquals("vidPhonk001", ranked.first().track.resolvedVideoId)
        assertEquals(RecommendationBucket.SELECTED_GENRE, ranked.first().bucket)
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test
    fun balanced70_20_10DistributionWhenAllBucketsHaveEnoughTracks() {
        val selected = (1..10).map {
            track("sel0000000$it", "Drift Phonk #$it", artist = "PhonkArtist$it", genre = "Phonk")
        }
        val related = (1..5).map {
            track("rel0000000$it", "Night Drive Synth #$it", artist = "FavArtist$it", genre = "Synthwave")
        }
        val discovery = (1..5).map {
            track("dis0000000$it", "Classical Violin #$it", artist = "ClassicArtist$it", genre = "Classical")
        }

        val signals = RecommendationSignals(
            selectedGenres = setOf("Phonk"),
            favoriteArtists = related.map { it.artist }.toSet(),
            personalizationEnabled = true,
            weights = RecommendationWeights(
                selectedGenreRatio = 0.70f,
                relatedBehaviorRatio = 0.20f,
                discoveryRatio = 0.10f
            )
        )

        val result = RecommendationEngine.scoreAndRankBalanced(
            candidates = selected + related + discovery,
            signals = signals,
            limit = 10
        )

        assertEquals(10, result.size)
        assertEquals(7, result.count { it.bucket == RecommendationBucket.SELECTED_GENRE })
        assertEquals(2, result.count { it.bucket == RecommendationBucket.RELATED_BEHAVIOR })
        assertEquals(1, result.count { it.bucket == RecommendationBucket.DISCOVERY })
    }

    @Test
    fun balancedRatioBackfillsGracefullyWhenBucketsInsufficient() {
        val selected = (1..6).map {
            track("onlyPhonk0$it", "Montagem Phonk #$it", artist = "BrArtist$it", genre = "Phonk")
        }
        val signals = RecommendationSignals(
            selectedGenres = setOf("Phonk"),
            personalizationEnabled = true
        )

        val result = RecommendationEngine.scoreAndRankBalanced(
            candidates = selected,
            signals = signals,
            limit = 6
        )

        // Does not force 20% related or 10% discovery when only real Phonk tracks exist
        assertEquals(6, result.size)
        assertTrue(result.all { it.bucket == RecommendationBucket.SELECTED_GENRE })
    }

    @Test
    fun gradualSkipDecayDoesNotHideTrackButExclusionFiltersHard() {
        val skippedOnce = track("vidSkip0001", "Hard Phonk Drop", artist = "A", genre = "Phonk")
        val fresh = track("vidFresh001", "Hard Phonk Rise", artist = "B", genre = "Phonk")
        val excluded = track("vidExcl0001", "Hard Phonk Banned", artist = "C", genre = "Phonk")
        val excludedGenreTrack = track("vidExclG001", "Slow Acoustic Love", artist = "D", genre = "Pop")

        val signals = RecommendationSignals(
            selectedGenres = setOf("Phonk"),
            excludedGenres = setOf("Pop"),
            excludedTrackKeys = setOf("yt:vidExcl0001"),
            trackSignals = mapOf(
                "yt:vidSkip0001" to TrackSignalSnapshot(trackKey = "yt:vidSkip0001", skipCount = 1)
            )
        )

        val ranked = RecommendationEngine.scoreAndRankBalanced(
            candidates = listOf(skippedOnce, fresh, excluded, excludedGenreTrack),
            signals = signals,
            limit = 10
        )

        val ids = ranked.map { it.track.resolvedVideoId }
        assertFalse("yt:vidExcl0001 must be filtered", "vidExcl0001" in ids)
        assertFalse("Excluded genre Pop must be filtered", "vidExclG001" in ids)
        assertTrue("Single skip must remain visible", "vidSkip0001" in ids)
        assertEquals("Fresh track should rank ahead of skipped track", "vidFresh001", ids.first())
    }

    @Test
    fun deduplicatesByVideoIdAndNormalizedTitleArtist() {
        val a = track("dQw4w9WgXcQ", "Montagem Phonk (Official Video)", artist = "DJ Phonk - Topic")
        val b = track("dQw4w9WgXcQ", "Montagem Phonk", artist = "DJ Phonk")
        val c = track("differentID", "Montagem Phonk [4K]", artist = "DJ Phonk")
        val d = track("uniqueTrack", "Drift Night", artist = "Kordhell")

        val deduped = RecommendationEngine.deduplicateTracks(
            tracks = listOf(a, b, c, d),
            alreadySeenKeys = emptySet(),
            alreadySeenContentKeys = emptySet()
        )
        assertEquals(2, deduped.size)
        assertEquals(listOf("dQw4w9WgXcQ", "uniqueTrack"), deduped.map { it.resolvedVideoId })

        val nextPage = RecommendationEngine.deduplicateTracks(
            tracks = listOf(a, track("newPageVid1", "Cowbell Bass", artist = "DVRST")),
            alreadySeenKeys = deduped.map { RecommendationEngine.stableTrackKey(it) }.toSet(),
            alreadySeenContentKeys = deduped.map { RecommendationEngine.normalizedContentKey(it) }.toSet()
        )
        assertEquals(1, nextPage.size)
        assertEquals("newPageVid1", nextPage.first().resolvedVideoId)
    }

    @Test
    fun buildMadeForYouMixesOnlyFromRealTracks() {
        val phonk = (1..5).map { track("phMix00000$it", "Phonk Beat $it", artist = "P$it", genre = "Phonk") }
        val liked = (1..3).map { track("lkMix00000$it", "Fav Track $it", artist = "L$it", genre = "Lo-fi") }
        val discovery = (1..4).map { track("dsMix00000$it", "Jazz Night $it", artist = "J$it", genre = "Classical") }

        val mixes = RecommendationEngine.buildMadeForYouMixes(
            allCandidates = phonk + liked,
            selectedGenres = listOf("Phonk"),
            likedTracks = liked,
            recentTracks = emptyList(),
            discoveryPool = discovery
        )

        assertTrue(mixes.any { it.id == "mfy_genre_phonk" && it.tracks.size == 5 })
        assertTrue(mixes.any { it.id == "mfy_favorites" && it.tracks.size == 3 })
        assertTrue(mixes.any { it.id == "mfy_discovery" && it.tracks.size == 4 })
        assertFalse(mixes.any { it.id == "mfy_recent" })
    }

    @Test
    fun preferenceBackupCodecRoundTripsAllCategoriesAndRatios() {
        val original = TastePrefs(
            selectedGenres = setOf("Phonk", "Brazilian Phonk", "Hip-Hop"),
            preferredSubgenres = setOf("Drift Phonk", "Montagem"),
            preferredMoods = setOf("Night Drive", "Hype / Workout"),
            preferredLanguages = setOf("English", "Portuguese"),
            excludedGenres = setOf("Classical"),
            personalizationEnabled = true,
            historyPaused = false,
            selectedGenreRatio = 0.70f,
            relatedBehaviorRatio = 0.20f,
            discoveryRatio = 0.10f,
            tasteCreatedAtMs = 1_700_000_000_000L,
            tasteUpdatedAtMs = 1_700_000_500_000L
        )

        val json = PreferenceBackupCodec.encode(original)
        val decoded = PreferenceBackupCodec.decode(json).getOrThrow()

        assertEquals(original.selectedGenres, decoded.selectedGenres)
        assertEquals(original.preferredSubgenres, decoded.preferredSubgenres)
        assertEquals(original.preferredMoods, decoded.preferredMoods)
        assertEquals(original.preferredLanguages, decoded.preferredLanguages)
        assertEquals(original.excludedGenres, decoded.excludedGenres)
        assertEquals(original.personalizationEnabled, decoded.personalizationEnabled)
        assertEquals(original.historyPaused, decoded.historyPaused)
        assertEquals(0.70f, decoded.selectedGenreRatio, 0.001f)
        assertEquals(0.20f, decoded.relatedBehaviorRatio, 0.001f)
        assertEquals(0.10f, decoded.discoveryRatio, 0.001f)
        assertEquals(original.tasteCreatedAtMs, decoded.tasteCreatedAtMs)
    }

    @Test
    fun dislikedArtistSuppressionAndSkippedUrlRanking() {
        val suppressed = track("sup0000001", "Heavy Phonk", artist = "BannedDJ", genre = "Phonk")
        val penalized = track("pen0000001", "Soft Phonk", artist = "MehDJ", genre = "Phonk")
        val skipped = track("skp0000001", "Skipped Phonk", artist = "SkipDJ", genre = "Phonk")
        val fresh = track("frsh000001", "Fresh Phonk", artist = "TopDJ", genre = "Phonk")

        val signals = RecommendationSignals(
            selectedGenres = setOf("Phonk"),
            dislikedArtistCounts = mapOf(
                "banneddj" to 3,
                "mehdj" to 1
            ),
            skippedTrackUrls = setOf(skipped.pageUrl)
        )

        val ranked = RecommendationEngine.scoreAndRankBalanced(
            candidates = listOf(suppressed, penalized, skipped, fresh),
            signals = signals,
            limit = 10
        )
        val ids = ranked.map { it.track.resolvedVideoId }

        assertFalse("Artist disliked >= 3 times must be suppressed", "sup0000001" in ids)
        assertTrue("Artist disliked once remains visible but penalized", "pen0000001" in ids)
        assertTrue("Skipped URL track remains visible", "skp0000001" in ids)
        assertEquals("Fresh track must outrank skipped and penalized tracks", "frsh000001", ids.first())
    }
}
