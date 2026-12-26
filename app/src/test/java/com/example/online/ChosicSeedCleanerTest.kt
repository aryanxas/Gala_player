package com.example.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChosicSeedCleanerTest {

    @Test
    fun `cleanTrackTitle strips official video lyrics slowed and brackets`() {
        assertEquals("Blinding Lights", ChosicSeedCleaner.cleanTrackTitle("Blinding Lights (Official Video)"))
        assertEquals("Starboy", ChosicSeedCleaner.cleanTrackTitle("Starboy [Lyrics] (feat. Daft Punk)"))
        assertEquals("METAMORPHOSIS", ChosicSeedCleaner.cleanTrackTitle("METAMORPHOSIS (Ultra Slowed)"))
        assertEquals("Running Up That Hill", ChosicSeedCleaner.cleanTrackTitle("Running Up That Hill - Official Music Video | HD"))
        assertEquals("Nightcall", ChosicSeedCleaner.cleanTrackTitle("Nightcall - Slowed + Reverb"))
    }

    @Test
    fun `cleanPrimaryArtist strips topic vevo and secondary artists`() {
        assertEquals("The Weeknd", ChosicSeedCleaner.cleanPrimaryArtist("The Weeknd - Topic"))
        assertEquals("Tame Impala", ChosicSeedCleaner.cleanPrimaryArtist("Tame Impala, Kevin Parker"))
        assertEquals("Daft Punk", ChosicSeedCleaner.cleanPrimaryArtist("Daft Punk feat. Pharrell Williams"))
        assertEquals("Simon & Garfunkel", ChosicSeedCleaner.cleanPrimaryArtist("Simon & Garfunkel"))
        assertEquals("", ChosicSeedCleaner.cleanPrimaryArtist("YouTube Music"))
    }

    @Test
    fun `buildSeedQuery combines clean title and primary artist without duplication`() {
        assertEquals(
            "Blinding Lights The Weeknd",
            ChosicSeedCleaner.buildSeedQuery("Blinding Lights (Official Audio)", "The Weeknd - Topic")
        )
        assertEquals(
            "Starboy The Weeknd",
            ChosicSeedCleaner.buildSeedQuery("The Weeknd - Starboy (Official Video)", "The Weeknd")
        )
        assertEquals(
            "Kerosene Crystal Castles",
            ChosicSeedCleaner.buildSeedQuery("Kerosene (Ultra Slowed)", "Crystal Castles, Slowed Lab")
        )
    }

    @Test
    fun `buildSeedCacheKey extracts youtube videoId when present`() {
        val k1 = ChosicSeedCleaner.buildSeedCacheKey("https://music.youtube.com/watch?v=4NRXx6U8ABQ", "Blinding Lights", "The Weeknd")
        val k2 = ChosicSeedCleaner.buildSeedCacheKey("https://youtu.be/4NRXx6U8ABQ", "Blinding Lights (Audio)", "The Weeknd")
        assertEquals("yt:4NRXx6U8ABQ", k1)
        assertEquals(k1, k2)
    }

    @Test
    fun `parseChosicCandidatesJson parses valid JSON and ignores junk`() {
        val json = """
            [
              {"title":"Midnight City","artist":"M83","coverUrl":"https://i.scdn.co/image/abc"},
              {"title":"Nightcall","artist":"Kavinsky","coverUrl":"javascript:alert(1)"},
              {"title":"","artist":"Empty"}
            ]
        """.trimIndent()
        val parsed = ChosicSeedCleaner.parseChosicCandidatesJson(json)
        assertEquals(2, parsed.size)
        assertEquals("Midnight City", parsed[0].title)
        assertEquals("M83", parsed[0].artist)
        assertEquals("https://i.scdn.co/image/abc", parsed[0].coverUrl)
        assertEquals("", parsed[1].coverUrl)
    }

    @Test
    fun `buildAsTracks deduplicates against seed and self and caps at 100`() {
        val candidates = mutableListOf(
            ChosicTrackCandidate("Blinding Lights (Official Audio)", "The Weeknd", "https://i.scdn.co/1"),
            ChosicTrackCandidate("Save Your Tears", "The Weeknd", "https://i.scdn.co/2"),
            ChosicTrackCandidate("Save Your Tears (Remix)", "The Weeknd", "https://i.scdn.co/3"),
            ChosicTrackCandidate("Preview", "Spotify", "")
        )
        for (i in 1..110) {
            candidates.add(ChosicTrackCandidate("Song Number $i", "Artist $i", "https://i.scdn.co/$i"))
        }
        val tracks = ChosicSeedCleaner.buildAsTracks(
            candidates = candidates,
            seedTitle = "Blinding Lights",
            seedArtist = "The Weeknd",
            limit = 100
        )
        assertEquals(100, tracks.size)
        assertFalse(tracks.any { it.title.contains("Blinding Lights") })
        assertFalse(tracks.any { it.title == "Preview" })
        assertEquals(1, tracks.count { it.title.startsWith("Save Your Tears") })
        assertTrue(tracks.all { ChosicSeedCleaner.isChosicKey(it.pageUrl) })
        assertTrue(tracks.all { it.resolvedVideoId.isEmpty() })
    }

    @Test
    fun `scoreYouTubeCandidate prefers exact title and artist over karaoke or slowed`() {
        val exact = OnlineTrack(
            title = "Midnight City",
            artist = "M83 - Topic",
            pageUrl = "https://music.youtube.com/watch?v=dX3k_QDnzHE",
            durationSeconds = 243L,
            thumbnailUrl = "",
            service = OnlineService.YOUTUBE_MUSIC
        )
        val karaoke = OnlineTrack(
            title = "Midnight City (Karaoke Version)",
            artist = "Karaoke Hits",
            pageUrl = "https://music.youtube.com/watch?v=aaaaaaaaaaa",
            durationSeconds = 240L,
            thumbnailUrl = "",
            service = OnlineService.YOUTUBE_MUSIC
        )
        val slowed = OnlineTrack(
            title = "Midnight City (Ultra Slowed + Reverb)",
            artist = "Slowed Lab",
            pageUrl = "https://music.youtube.com/watch?v=bbbbbbbbbbb",
            durationSeconds = 295L,
            thumbnailUrl = "",
            service = OnlineService.YOUTUBE_MUSIC
        )
        val exactScore = ChosicSeedCleaner.scoreYouTubeCandidate("Midnight City", "M83", exact)
        val karaokeScore = ChosicSeedCleaner.scoreYouTubeCandidate("Midnight City", "M83", karaoke)
        val slowedScore = ChosicSeedCleaner.scoreYouTubeCandidate("Midnight City", "M83", slowed)
        assertTrue("Expected exact ($exactScore) > karaoke ($karaokeScore)", exactScore > karaokeScore + 80)
        assertTrue("Expected exact ($exactScore) > slowed ($slowedScore)", exactScore > slowedScore + 60)
    }

    @Test
    fun `isSameTrack keeps distinct numbered tracks and deduplicates variants`() {
        assertTrue(
            ChosicSeedCleaner.isSameTrack(
                "Blinding Lights",
                "The Weeknd",
                "Blinding Lights (Official Video)",
                "The Weeknd - Topic"
            )
        )
        assertFalse(
            ChosicSeedCleaner.isSameTrack(
                "Track 1",
                "Artist 1",
                "Track 10",
                "Artist 10"
            )
        )
        assertFalse(
            ChosicSeedCleaner.isSameTrack(
                "Symphony Part 1",
                "Composer X",
                "Symphony Part 2",
                "Composer X"
            )
        )
    }
}
