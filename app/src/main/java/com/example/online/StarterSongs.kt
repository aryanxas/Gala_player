package com.example.online

import androidx.compose.ui.graphics.Color
import java.net.URLDecoder

/**
 * Exact 20 first-time preference tracks shown when no hidden `.galaprefer` file is found.
 * Each song carries its YouTube Music [sourceUrl], canonical [genre], [bestPartStartSec]
 * preview timestamp, and [trendingQuery] so previews jump straight to the hook and the
 * Discovery Drawer serves trending tracks from every genre the user picks.
 */
data class StarterSongOption(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String,
    val sourceUrl: String,
    val bestPartStartSec: Int,
    val trendingQuery: String,
    val accentColor: Color
) {
    val displayKey: String get() = "$title - $artist"

    /** Formatted `m:ss` label for the song's iconic hook / best part timestamp. */
    val bestPartLabel: String
        get() {
            val mins = bestPartStartSec / 60
            val secs = bestPartStartSec % 60
            return "$mins:${secs.toString().padStart(2, '0')}"
        }

    /** Extracts a YouTube Music browse ID (e.g. `MPREb_4U7yfKKFZLv`) when [sourceUrl] points to `/browse/`. */
    val browseId: String?
        get() = BROWSE_ID_REGEX.find(sourceUrl)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

    /** Extracts and decodes the `q=` query from a `music.youtube.com/search?q=...` link. */
    val urlSearchQuery: String?
        get() {
            val raw = SEARCH_QUERY_REGEX.find(sourceUrl)?.groupValues?.getOrNull(1) ?: return null
            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                .replace(Regex("""^#+"""), "")
                .replace('+', ' ')
                .trim()
            return decoded.takeIf { it.isNotBlank() }
        }

    val searchQuery: String
        get() = "$title $artist"

    companion object {
        private val BROWSE_ID_REGEX = Regex("""music\.youtube\.com/browse/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
        private val SEARCH_QUERY_REGEX = Regex("""[?&]q=([^&]+)""", RegexOption.IGNORE_CASE)
    }
}

val GALA_STARTER_SONGS: List<StarterSongOption> = listOf(
    StarterSongOption(
        id = "blinding_lights",
        title = "Blinding Lights",
        artist = "The Weeknd",
        genre = "Synthwave Pop",
        sourceUrl = "https://music.youtube.com/browse/MPREb_4U7yfKKFZLv",
        bestPartStartSec = 52,
        trendingQuery = "synthwave pop hits",
        accentColor = Color(0xFFFF3366)
    ),
    StarterSongOption(
        id = "cruel_summer",
        title = "Cruel Summer",
        artist = "Taylor Swift",
        genre = "Pop",
        sourceUrl = "https://music.youtube.com/search?q=%23cruelsummer",
        bestPartStartSec = 44,
        trendingQuery = "english pop hits",
        accentColor = Color(0xFFFF7EB6)
    ),
    StarterSongOption(
        id = "kesariya",
        title = "Kesariya",
        artist = "Arijit Singh",
        genre = "Bollywood",
        sourceUrl = "https://music.youtube.com/search?q=%23kesariya",
        bestPartStartSec = 58,
        trendingQuery = "hindi bollywood hits",
        accentColor = Color(0xFFFF9F43)
    ),
    StarterSongOption(
        id = "husn",
        title = "Husn",
        artist = "Anuv Jain",
        genre = "Indie Hindi",
        sourceUrl = "https://music.youtube.com/search?q=%23husn",
        bestPartStartSec = 63,
        trendingQuery = "indian indie acoustic hindi",
        accentColor = Color(0xFFF6C973)
    ),
    StarterSongOption(
        id = "295",
        title = "295",
        artist = "Sidhu Moose Wala",
        genre = "Punjabi Hip-Hop",
        sourceUrl = "https://music.youtube.com/search?q=295+Sidhu+Moose+Wala",
        bestPartStartSec = 42,
        trendingQuery = "punjabi hip hop hits",
        accentColor = Color(0xFFFF5E57)
    ),
    StarterSongOption(
        id = "sicko_mode",
        title = "SICKO MODE",
        artist = "Travis Scott",
        genre = "Hip-Hop & Trap",
        sourceUrl = "https://music.youtube.com/search?q=SICKO+MODE+Travis+Scott",
        bestPartStartSec = 61,
        trendingQuery = "trap hip hop hits",
        accentColor = Color(0xFFA55EEA)
    ),
    StarterSongOption(
        id = "snooze",
        title = "Snooze",
        artist = "SZA",
        genre = "R&B",
        sourceUrl = "https://music.youtube.com/search?q=Snooze+SZA",
        bestPartStartSec = 44,
        trendingQuery = "rnb soul hits",
        accentColor = Color(0xFF45AAF2)
    ),
    StarterSongOption(
        id = "do_i_wanna_know",
        title = "Do I Wanna Know?",
        artist = "Arctic Monkeys",
        genre = "Indie Rock",
        sourceUrl = "https://music.youtube.com/search?q=Do+I+Wanna+Know+Arctic+Monkeys",
        bestPartStartSec = 36,
        trendingQuery = "indie alternative rock hits",
        accentColor = Color(0xFFCBD5E1)
    ),
    StarterSongOption(
        id = "bohemian_rhapsody",
        title = "Bohemian Rhapsody",
        artist = "Queen",
        genre = "Classic Rock",
        sourceUrl = "https://music.youtube.com/search?q=Bohemian+Rhapsody+Queen",
        bestPartStartSec = 55,
        trendingQuery = "classic rock anthems",
        accentColor = Color(0xFFF59E0B)
    ),
    StarterSongOption(
        id = "midnight_city",
        title = "Midnight City",
        artist = "M83",
        genre = "Electronic Synth-Pop",
        sourceUrl = "https://music.youtube.com/search?q=Midnight+City+M83",
        bestPartStartSec = 50,
        trendingQuery = "electronic synth pop hits",
        accentColor = Color(0xFF38BDF8)
    ),
    StarterSongOption(
        id = "lofi_rain",
        title = "Lofi Rain",
        artist = "Lofi Girl",
        genre = "Lo-Fi",
        sourceUrl = "https://music.youtube.com/search?q=Lofi+Rain+Lofi+Girl",
        bestPartStartSec = 15,
        trendingQuery = "lofi chill beats rain",
        accentColor = Color(0xFF6EE7B7)
    ),
    StarterSongOption(
        id = "metamorphosis",
        title = "METAMORPHOSIS",
        artist = "INTERWORLD",
        genre = "Drift Phonk",
        sourceUrl = "https://music.youtube.com/search?q=METAMORPHOSIS+INTERWORLD",
        bestPartStartSec = 24,
        trendingQuery = "drift phonk hits",
        accentColor = Color(0xFFFB7185)
    ),
    StarterSongOption(
        id = "montagem_coral",
        title = "MONTAGEM CORAL",
        artist = "DJ Holanda, MC GW, MC Th",
        genre = "Brazilian Phonk",
        sourceUrl = "https://music.youtube.com/search?q=MONTAGEM+CORAL+DJ+Holanda",
        bestPartStartSec = 22,
        trendingQuery = "brazilian phonk montagem",
        accentColor = Color(0xFF00E5FF)
    ),
    StarterSongOption(
        id = "rave",
        title = "Rave",
        artist = "Dxrk ダーク",
        genre = "Dark Phonk",
        sourceUrl = "https://music.youtube.com/search?q=Rave+Dxrk",
        bestPartStartSec = 30,
        trendingQuery = "dark phonk cowbell",
        accentColor = Color(0xFFEF4444)
    ),
    StarterSongOption(
        id = "slay",
        title = "SLAY!",
        artist = "Eternxlkz",
        genre = "Hard Phonk",
        sourceUrl = "https://music.youtube.com/search?q=SLAY+Eternxlkz",
        bestPartStartSec = 28,
        trendingQuery = "hard phonk workout hits",
        accentColor = Color(0xFFC084FC)
    ),
    StarterSongOption(
        id = "naatu_naatu",
        title = "Naatu Naatu",
        artist = "Rahul Sipligunj, Kaala Bhairava",
        genre = "Telugu Mass",
        sourceUrl = "https://music.youtube.com/search?q=Naatu+Naatu",
        bestPartStartSec = 58,
        trendingQuery = "telugu tollywood mass hits",
        accentColor = Color(0xFFFACC15)
    ),
    StarterSongOption(
        id = "arabic_kuthu",
        title = "Arabic Kuthu",
        artist = "Anirudh Ravichander, Jonita Gandhi",
        genre = "Tamil Kollywood",
        sourceUrl = "https://music.youtube.com/search?q=Arabic+Kuthu",
        bestPartStartSec = 46,
        trendingQuery = "tamil kollywood hits",
        accentColor = Color(0xFFFF6B35)
    ),
    StarterSongOption(
        id = "kurchi_madathapetti",
        title = "Kurchi Madathapetti",
        artist = "Thaman S, Sri Krishna, Sahithi Chaganti",
        genre = "Telugu Dance",
        sourceUrl = "https://music.youtube.com/search?q=Kurchi+Madathapetti",
        bestPartStartSec = 44,
        trendingQuery = "telugu dance party songs",
        accentColor = Color(0xFF2DD4BF)
    ),
    StarterSongOption(
        id = "illuminati",
        title = "Illuminati",
        artist = "Sushin Shyam, Dabzee",
        genre = "Malayalam",
        sourceUrl = "https://music.youtube.com/search?q=Illuminati+Sushin+Shyam",
        bestPartStartSec = 52,
        trendingQuery = "malayalam mollywood hits",
        accentColor = Color(0xFF818CF8)
    ),
    StarterSongOption(
        id = "belageddu",
        title = "Belageddu",
        artist = "Vijay Prakash",
        genre = "Kannada",
        sourceUrl = "https://music.youtube.com/search?q=Belageddu+Vijay+Prakash",
        bestPartStartSec = 50,
        trendingQuery = "kannada sandalwood hits",
        accentColor = Color(0xFF34D399)
    )
)

/**
 * Resolves a human-friendly trending search query for any selected genre label.
 */
fun trendingQueryForGenre(genre: String): String {
    val match = GALA_STARTER_SONGS.firstOrNull { it.genre.equals(genre.trim(), ignoreCase = true) }
    if (match != null) return match.trendingQuery
    val clean = genre.trim()
    return if (clean.isNotBlank()) "$clean hits" else "worldwide viral music hits"
}

/**
 * Maps selected starter song keys (`"Title - Artist"`) or IDs back to distinct genres in order.
 */
fun genresForStarterSongs(selectedKeys: List<String>): List<String> {
    if (selectedKeys.isEmpty()) return emptyList()
    val byId = GALA_STARTER_SONGS.associateBy { it.id.lowercase() }
    val byDisplay = GALA_STARTER_SONGS.associateBy { it.displayKey.lowercase() }
    val byTitle = GALA_STARTER_SONGS.associateBy { it.title.lowercase() }
    return selectedKeys.mapNotNull { raw ->
        val norm = raw.trim().lowercase()
        (byId[norm] ?: byDisplay[norm] ?: byTitle[norm])?.genre
    }.distinct()
}
