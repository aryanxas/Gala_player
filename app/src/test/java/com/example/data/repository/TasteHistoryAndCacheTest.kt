package com.example.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GalaDatabase
import com.example.diagnostics.PerformanceTracker
import com.example.engine.taste.TastePrefs
import com.example.online.FeedCacheManager
import com.example.online.OnlineService
import com.example.online.OnlineTrack
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TasteHistoryAndCacheTest {

    private lateinit var context: Context
    private lateinit var db: GalaDatabase
    private lateinit var repo: TasteHistoryRepository
    private lateinit var cacheManager: FeedCacheManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GalaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = TasteHistoryRepository(db.tasteHistoryDao())
        cacheManager = FeedCacheManager(context)
        PerformanceTracker.resetCounters()
    }

    @After
    fun tearDown() {
        runBlocking { cacheManager.clearAll() }
        db.close()
    }

    @Test
    fun roomHistorySanitizesExpiringStreamUrlsAndBuildsSignals() = runBlocking {
        val trackWithSignedUrl = OnlineTrack(
            title = "Montagem Supersonic",
            artist = "Jmilton",
            pageUrl = "https://rr3---sn-abc.googlevideo.com/videoplayback?expires=12345&signature=xyz",
            durationSeconds = 92L,
            thumbnailUrl = "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
            service = OnlineService.YOUTUBE_MUSIC,
            genre = "Brazilian Phonk",
            resolvedVideoId = "abc12345678"
        )

        repo.recordTrackEvent(trackWithSignedUrl, TasteHistoryRepository.EVENT_STARTED)
        repo.recordTrackEvent(trackWithSignedUrl, TasteHistoryRepository.EVENT_FAVORITED)
        repo.recordTrackEvent(trackWithSignedUrl, TasteHistoryRepository.EVENT_SKIPPED)

        val recent = repo.recentPlayedTracks.first()
        assertEquals(1, recent.size)
        val storedUrl = recent.first().pageUrl
        assertFalse("Signed googlevideo URL must never be stored", storedUrl.contains("googlevideo"))
        assertFalse("Expires param must never be stored", storedUrl.contains("expires="))
        assertEquals("https://music.youtube.com/watch?v=abc12345678", storedUrl)

        val signals = repo.buildSignalsSnapshot(TastePrefs(selectedGenres = setOf("Phonk")))
        assertTrue(signals.favoriteArtists.contains("Jmilton"))
        val snap = signals.trackSignals["yt:abc12345678"]
        assertNotNull(snap)
        assertEquals(1, snap?.playCount)
        assertEquals(1, snap?.skipCount)
        assertTrue(snap?.isFavorite == true)
    }

    @Test
    fun excludeAndClearOperationsWorkCleanly() = runBlocking {
        val t1 = OnlineTrack(
            title = "Drift Phonk Hit",
            artist = "Kordhell",
            pageUrl = "https://music.youtube.com/watch?v=kordhell123",
            durationSeconds = 150L,
            thumbnailUrl = "",
            service = OnlineService.YOUTUBE_MUSIC,
            genre = "Phonk",
            resolvedVideoId = "kordhell123"
        )
        repo.recordTrackEvent(t1, TasteHistoryRepository.EVENT_STARTED)
        assertEquals(1, repo.recentPlayedTracks.first().size)

        repo.excludeTrackFromRecommendations(t1)
        assertTrue(repo.recentPlayedTracks.first().isEmpty())
        val signals = repo.buildSignalsSnapshot(TastePrefs())
        assertTrue("yt:kordhell123" in signals.excludedTrackKeys)

        repo.resetRecommendationLearning()
        val afterReset = repo.buildSignalsSnapshot(TastePrefs())
        assertTrue(afterReset.trackSignals.isEmpty())
        assertTrue(afterReset.excludedTrackKeys.isEmpty())
    }

    @Test
    fun feedCacheManagerHandlesTtlSnapshotAndInFlightDedup() = runBlocking {
        val sample = listOf(
            OnlineTrack(
                title = "Phonk Track",
                artist = "Artist",
                pageUrl = "https://music.youtube.com/watch?v=phonk000001",
                durationSeconds = 120L,
                thumbnailUrl = "",
                service = OnlineService.YOUTUBE_MUSIC,
                genre = "Phonk",
                resolvedVideoId = "phonk000001"
            )
        )

        // Disk snapshot round-trip + clear
        cacheManager.saveHomeSnapshot("All Music", sample)
        val loaded = cacheManager.loadHomeSnapshot("All Music")
        assertNotNull(loaded)
        assertEquals(1, loaded?.tracks?.size)
        assertEquals("phonk000001", loaded?.tracks?.first()?.resolvedVideoId)
        assertTrue(cacheManager.diskSizeBytes() > 0L)

        // TTL expiry
        cacheManager.putCachedQuery("phonk music", sample)
        assertNotNull(cacheManager.getCachedQuery("phonk music", ttlMs = 60_000L))
        assertNull(cacheManager.getCachedQuery("phonk music", ttlMs = -1L))

        // In-flight request coalescing: 4 concurrent callers share 1 fetcher call
        val calls = AtomicInteger(0)
        val results = (1..4).map {
            async {
                cacheManager.getOrFetchQuery("coalesce_key") {
                    calls.incrementAndGet()
                    delay(40L)
                    sample
                }
            }
        }.awaitAll()

        assertEquals(1, calls.get())
        assertTrue(results.all { it.size == 1 })
        val snap = PerformanceTracker.captureSnapshot(context)
        assertEquals(1, snap.networkRequests)
        assertTrue("Concurrent duplicate requests should be deduped", snap.networkDeduped >= 3)

        cacheManager.clearAll()
        assertNull(cacheManager.loadHomeSnapshot("All Music"))
        assertEquals(0, cacheManager.memoryEntryCount())
    }

    @Test
    fun performanceTrackerReportsUnmeasuredAsNegativeOneAndTracksRealCounts() {
        PerformanceTracker.resetCounters()
        val initial = PerformanceTracker.captureSnapshot(context)
        assertEquals(-1L, initial.lastDbQueryMs)
        assertEquals(-1.0, initial.artworkCacheHitRatePct, 0.001)
        assertEquals(-1.0, initial.networkCacheHitRatePct, 0.001)

        PerformanceTracker.recordDbQuery(12L)
        PerformanceTracker.recordDbQuery(28L)
        PerformanceTracker.recordArtworkMemHit()
        PerformanceTracker.recordArtworkNetworkLoad()
        val updated = PerformanceTracker.captureSnapshot(context)

        assertEquals(2, updated.dbQueryCount)
        assertEquals(28L, updated.lastDbQueryMs)
        assertEquals(20.0, updated.avgDbQueryMs, 0.001)
        assertEquals(50.0, updated.artworkCacheHitRatePct, 0.001)
    }
}
