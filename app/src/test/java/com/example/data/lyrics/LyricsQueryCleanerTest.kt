package com.example.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsQueryCleanerTest {

    @Test
    fun stripsAllBracketStylesWithoutRegexError() {
        val cleaned = LyricsQueryCleaner.stripAllBrackets("Song Name (Live) [Deluxe] {Bonus}")
        assertEquals("Song Name", cleaned)
    }

    @Test
    fun cleansYouTubeJunkFromTitleAndLabelArtist() {
        val candidates = LyricsQueryCleaner.buildCandidates(
            rawTitle = "Arijit Singh - Tum Hi Ho (Official Video) [4K] #shorts | T-Series",
            rawArtist = "T-Series"
        )
        assertTrue(candidates.isNotEmpty())
        assertEquals("Tum Hi Ho", candidates.first().title)
        assertEquals("Arijit Singh", candidates.first().artist)
    }

    @Test
    fun handlesSoundtrackFromTagInsideBrackets() {
        val cleaned = LyricsQueryCleaner.cleanTitle("""Kesariya (From "Brahmastra") - Official Video""")
        assertFalse(cleaned.contains("Official Video", ignoreCase = true))
        assertEquals("Kesariya", cleaned)
    }
}
