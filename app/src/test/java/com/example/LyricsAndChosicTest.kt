package com.example

import com.example.data.lyrics.LrclibResult
import com.example.data.lyrics.LyricsExtractor
import com.example.data.lyrics.LyricsQueryCandidate
import com.example.data.lyrics.LyricsQueryCleaner
import com.example.data.lyrics.YtMusicLyricsClient
import com.example.model.LyricsSource
import com.example.online.ChosicSeedCleaner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAndChosicTest {

    @Test
    fun `cleans YouTube junk suffixes soundtrack tags and label channels`() {
        assertEquals(
            "Kesariya",
            LyricsQueryCleaner.cleanTitle("Kesariya (From \"Brahmāstra\") | Full Video Song | T-Series #shorts")
        )
        assertEquals(
            "Tum Hi Ho",
            LyricsQueryCleaner.cleanTitle("Tum Hi Ho - Slowed + Reverb (Lyrical Video) [4K]")
        )
        assertEquals("", LyricsQueryCleaner.cleanArtist("T-Series"))
        assertEquals("", LyricsQueryCleaner.cleanArtist("Sony Music India"))
        assertEquals("Arijit Singh", LyricsQueryCleaner.cleanArtist("Arijit Singh - Topic"))
        assertEquals("The Weeknd", LyricsQueryCleaner.cleanArtist("The Weeknd VEVO"))
    }

    @Test
    fun `splits artist dash title when channel is a label`() {
        val candidates = LyricsQueryCleaner.buildCandidates(
            rawTitle = "Arijit Singh - Apna Bana Le | Official Video | Zee Music Company",
            rawArtist = "Zee Music Company"
        )
        assertTrue("Expected non-empty candidates", candidates.isNotEmpty())
        assertEquals("Apna Bana Le", candidates.first().title)
        assertEquals("Arijit Singh", candidates.first().artist)
    }

    @Test
    fun `waterfall prefers synced lyrics from later source over earlier plain fallback`() = runBlocking {
        val candidates = listOf(LyricsQueryCandidate("Sample Song", "Sample Artist"))
        var ovhCalled = false
        val result = LyricsExtractor.resolveWaterfall(
            candidates = candidates,
            fetchFromLrclib = {
                LrclibResult.Found(
                    rawLyrics = "plain line 1\nplain line 2",
                    isSynced = false,
                    matchedTitle = "Sample Song",
                    matchedArtist = "Sample Artist",
                    source = LyricsSource.ONLINE_LRCLIB
                )
            },
            fetchFromYtMusic = {
                LrclibResult.Found(
                    rawLyrics = "[00:01.00]synced line 1\n[00:04.50]synced line 2\n[00:08.00]synced line 3",
                    isSynced = true,
                    matchedTitle = "Sample Song",
                    matchedArtist = "Sample Artist",
                    source = LyricsSource.ONLINE_YTMUSIC
                )
            },
            fetchFromLyricsOvh = {
                ovhCalled = true
                LrclibResult.NotFound
            }
        )
        assertTrue(result is LrclibResult.Found)
        val found = result as LrclibResult.Found
        assertTrue(found.isSynced)
        assertEquals(LyricsSource.ONLINE_YTMUSIC, found.source)
        assertFalse("lyrics.ovh should be skipped once synced lyrics are found", ovhCalled)
    }

    @Test
    fun `waterfall falls back to lyrics ovh when synced sources miss`() = runBlocking {
        val candidates = listOf(LyricsQueryCandidate("Rare Track", "Indie Artist"))
        val result = LyricsExtractor.resolveWaterfall(
            candidates = candidates,
            fetchFromLrclib = { LrclibResult.NotFound },
            fetchFromYtMusic = { LrclibResult.NotFound },
            fetchFromLyricsOvh = {
                LrclibResult.Found(
                    rawLyrics = "Line one of rare track\nLine two of rare track",
                    isSynced = false,
                    matchedTitle = "Rare Track",
                    matchedArtist = "Indie Artist",
                    source = LyricsSource.ONLINE_LYRICSOVH
                )
            }
        )
        assertTrue(result is LrclibResult.Found)
        val found = result as LrclibResult.Found
        assertFalse(found.isSynced)
        assertEquals(LyricsSource.ONLINE_LYRICSOVH, found.source)
    }

    @Test
    fun `formats timed LRC timestamps accurately`() {
        assertEquals("[00:00.00]", YtMusicLyricsClient.formatLrcTimestamp(0L))
        assertEquals("[01:05.42]", YtMusicLyricsClient.formatLrcTimestamp(65_429L))
        assertEquals("[03:59.99]", YtMusicLyricsClient.formatLrcTimestamp(239_990L))
    }

    @Test
    fun `builds deduplicated Chosic seed query variants`() {
        val variants = ChosicSeedCleaner.buildSeedQueryVariants(
            rawTitle = "The Weeknd - Blinding Lights (Official Audio)",
            rawArtist = "The Weeknd - Topic"
        )
        assertTrue(variants.isNotEmpty())
        assertTrue(variants.any { it.contains("Blinding Lights", ignoreCase = true) })
        assertEquals(variants.size, variants.distinct().size)
    }
}
