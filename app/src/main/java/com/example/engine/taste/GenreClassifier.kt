package com.example.engine.taste

import com.example.data.local.TrackEntity
import com.example.model.MoodTag
import java.util.Locale

/**
 * Offline-first Taste Engine genre & mood classifier.
 * Priority Chain:
 * 1. Embedded audio tags / SoundCloud genre & tag_list metadata
 * 2. Smart title/filename parser (strips messy noise + keyword heuristics)
 * 3. BPM + Mood fusion (inherits baseline mood from scanned BPM)
 */
object GenreClassifier {

    private val noiseBracketRegex = Regex("""[\(\[]\s*(from\s+[^)\]]*|official\s*(audio|video|lyric\s*video|music\s*video)?|lyrics?|lyric\s*video|hd|hq|4k|320\s*kbps|128\s*kbps|flac|wav|mp3|m4a|audio\s*only)\s*[\)\]]""", RegexOption.IGNORE_CASE)
    private val noiseTokenRegex = Regex("""\b(official\s*audio|official\s*video|lyrics?|320\s*kbps|128\s*kbps|256\s*kbps|flac|mp3|wav|m4a|audio)\b""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""\s+""")

    private val keywordRules: List<Pair<String, List<String>>> = listOf(
        "Phonk" to listOf("phonk", "drift", "cowbell", "brazilian phonk", "automotivo", "montagem"),
        "Funk" to listOf("funk", "baile", "vazio", "favela", "krushfunk", "slap house"),
        "Slowed & Reverb" to listOf("slowed", "ultra slowed", "super slowed", "reverb", "sped up", "nightcore", "8d audio"),
        "Lo-Fi" to listOf("lofi", "lo-fi", "lo fi", "study beats", "chillhop", "tape hiss"),
        "Ambient" to listOf("ambient", "atmosphere", "soundscape", "sleep music", "rain", "meditation", "drone"),
        "Acoustic" to listOf("acoustic", "unplugged", "guitar cover", "piano cover", "stripped"),
        "Classical" to listOf("classical", "symphony", "sonata", "concerto", "orchestra", "beethoven", "mozart", "chopin", "violin", "cello"),
        "Ghazal" to listOf("ghazal", "qawwali", "sufi", "mehdi hassan", "jagjit"),
        "Punjabi" to listOf("punjabi", "bhangra", "sidhu", "karan aujla", "diljit", "ap dhillon", "moose wala"),
        "Bollywood" to listOf("bollywood", "hindi", "arijit", "pritam", "a.r. rahman", "shreya", "atif", "desi"),
        "Hip-Hop / Rap" to listOf("hip hop", "hip-hop", "hiphop", "rap", "trap", "drill", "freestyle", "cypher", "boom bap", "grime"),
        "EDM / Electronic" to listOf("edm", "house", "techno", "trance", "dubstep", "dnb", "drum and bass", "future bass", "electronic", "electro"),
        "Synthwave" to listOf("synthwave", "retrowave", "vaporwave", "cyberpunk", "outrun"),
        "Remix / Club" to listOf("remix", "mashup", "bootleg", "club mix", "extended mix", "vip mix", "flip"),
        "Rock" to listOf("rock", "metal", "punk", "grunge", "alt rock", "guitar", "hardcore", "emo"),
        "R&B / Soul" to listOf("r&b", "rnb", "soul", "neo soul", "neo-soul", "slow jam"),
        "Workout / Hype" to listOf("workout", "gym", "beast mode", "hype", "hardstyle", "pr music", "running"),
        "Sad / Melancholic" to listOf("sad", "heartbreak", "lonely", "cry", "depressed", "melancholic", "broken"),
        "Pop" to listOf("pop", "k-pop", "kpop", "j-pop", "jpop", "synthpop", "indie pop", "dance pop"),
        "Indie" to listOf("indie", "bedroom pop", "shoegaze", "dream pop", "folk")
    )

    fun cleanTitle(raw: String): String {
        val noExt = raw.replace(Regex("""\.(mp3|flac|wav|m4a|ogg|opus|aac)$""", RegexOption.IGNORE_CASE), "")
        val noUnderscore = noExt.replace('_', ' ')
        val noNoiseBrackets = noiseBracketRegex.replace(noUnderscore, " ")
        val noNoiseTokens = noiseTokenRegex.replace(noNoiseBrackets, " ")
        return multiSpaceRegex.replace(noNoiseTokens, " ").trim()
    }

    /**
     * Classifies a local [TrackEntity]. Preserves existing [TrackTasteMeta] if [manualOverride] is true.
     */
    fun classifyLocalTrack(
        track: TrackEntity,
        existing: TrackTasteMeta? = null
    ): TrackTasteMeta {
        if (existing != null && existing.manualOverride) return existing

        val haystack = listOf(
            cleanTitle(track.title),
            track.artist,
            track.album,
            cleanTitle(track.displayName)
        ).joinToString(" ").lowercase(Locale.ROOT)

        return classifyFromTextAndBpm(
            trackKey = track.fingerprint,
            rawGenreTag = null,
            haystack = haystack,
            bpm = track.bpm,
            mood = track.moodTag,
            existing = existing
        )
    }

    /**
     * Classifies a SoundCloud track using returned genre/tags/title/artist metadata.
     */
    fun classifySoundCloudTrack(
        trackKey: String,
        title: String,
        artist: String,
        genreTag: String? = null,
        tagList: String? = null,
        existing: TrackTasteMeta? = null
    ): TrackTasteMeta {
        if (existing != null && existing.manualOverride) return existing

        val haystack = listOf(
            genreTag.orEmpty(),
            tagList.orEmpty(),
            cleanTitle(title),
            artist
        ).joinToString(" ").lowercase(Locale.ROOT)

        return classifyFromTextAndBpm(
            trackKey = trackKey,
            rawGenreTag = genreTag,
            haystack = haystack,
            bpm = null,
            mood = MoodTag.UNANALYZED,
            existing = existing
        )
    }

    private fun classifyFromTextAndBpm(
        trackKey: String,
        rawGenreTag: String?,
        haystack: String,
        bpm: Int?,
        mood: MoodTag,
        existing: TrackTasteMeta?
    ): TrackTasteMeta {
        val matched = mutableListOf<String>()

        // 1. Metadata genre tag priority
        val normalizedRaw = rawGenreTag?.trim()?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
        if (normalizedRaw != null) {
            val lowerRaw = normalizedRaw.lowercase(Locale.ROOT)
            val mapped = keywordRules.firstOrNull { (_, terms) ->
                terms.any { lowerRaw.contains(it) }
            }?.first
            matched += mapped ?: normalizedRaw.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }

        // 2. Title / filename / tag heuristics
        keywordRules.forEach { (genre, terms) ->
            if (terms.any { haystack.contains(it) } && genre !in matched) {
                matched += genre
            }
        }

        // Keep prior online enrichment if heuristics didn't add a stronger manual override
        val preserveOnline = existing != null &&
            (existing.enrichedSource == "musicbrainz" || existing.enrichedSource == "itunes") &&
            existing.primaryGenre.isNotBlank()

        val primary = when {
            preserveOnline -> existing!!.primaryGenre
            matched.isNotEmpty() -> matched.first()
            bpm != null && bpm < 85 -> "Ambient"
            bpm != null && bpm in 85..115 -> "Lo-Fi"
            bpm != null && bpm > 132 -> "Phonk"
            bpm != null && bpm > 115 -> "EDM / Electronic"
            else -> "General Mix"
        }

        val subGenres = matched.filter { it != primary }.take(3)

        // 3. BPM + Mood fusion
        val moodTags = linkedSetOf<String>()
        if (mood != MoodTag.UNANALYZED) {
            moodTags += mood.displayName
        }
        val isSlowed = haystack.contains("slowed") || haystack.contains("acoustic") || haystack.contains("ambient")
        val isHype = haystack.contains("workout") || haystack.contains("phonk") || haystack.contains("ultra") || haystack.contains("gym")
        when {
            bpm != null && bpm < 85 -> {
                moodTags += if (isSlowed) "Chill" else "Calm"
            }
            bpm != null && bpm in 85..115 -> {
                moodTags += "Focused"
                if (haystack.contains("love") || haystack.contains("acoustic") || haystack.contains("bollywood")) {
                    moodTags += "Warm"
                }
            }
            bpm != null && bpm > 120 -> {
                moodTags += "Energetic"
                if (isHype || bpm >= 138) moodTags += "Intense"
            }
            else -> {
                val inferred = TasteColdStartVibes.moodForGenre(primary)
                if (inferred != MoodTag.UNANALYZED) moodTags += inferred.displayName
            }
        }
        if (haystack.contains("sad") || haystack.contains("heartbreak")) moodTags += "Calm"
        if (haystack.contains("chill") || haystack.contains("lofi")) moodTags += "Chill"

        val energyHint = when {
            bpm != null -> ((bpm - 65f) / 95f).coerceIn(0.12f, 0.98f)
            isHype -> 0.85f
            isSlowed -> 0.30f
            primary in setOf("Phonk", "Workout / Hype", "EDM / Electronic", "Remix / Club") -> 0.82f
            primary in setOf("Lo-Fi", "Ambient", "Classical", "Ghazal", "Slowed & Reverb") -> 0.32f
            else -> 0.56f
        }

        val subGenreList = subGenres
        val moodTagList = moodTags.toList()
        val source = if (preserveOnline) existing!!.enrichedSource else if (normalizedRaw != null) "metadata" else "local_heuristic"
        val unchanged = existing != null &&
            existing.primaryGenre == primary &&
            existing.subGenres == subGenreList &&
            existing.moodTags == moodTagList &&
            existing.energyHint == energyHint &&
            existing.enrichedSource == source &&
            !existing.manualOverride

        return TrackTasteMeta(
            trackKey = trackKey,
            primaryGenre = primary,
            subGenres = subGenreList,
            moodTags = moodTagList,
            energyHint = energyHint,
            year = existing?.year,
            manualOverride = false,
            enrichedSource = source,
            updatedAtMs = if (unchanged) existing!!.updatedAtMs else System.currentTimeMillis()
        )
    }
}
