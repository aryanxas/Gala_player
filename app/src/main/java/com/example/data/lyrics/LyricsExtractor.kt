package com.example.data.lyrics

import kotlinx.coroutines.CancellationException

/**
 * Synced-first multi-source lyrics waterfall:
 * 1. **LRCLIB** (exact → fuzzy search → relaxed title-only)
 * 2. **YouTube Music InnerTube** (timed/synced lyrics when available, else plain)
 * 3. **lyrics.ovh** (plain lyrics fallback when no earlier source matched)
 *
 * Plain lyrics found early are held in reserve while remaining synced-capable
 * sources are queried, ensuring timestamped synced lyrics always win when available.
 */
object LyricsExtractor {

    suspend fun fetchLyrics(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String = "",
        durationMs: Long = 0L,
        knownYouTubeVideoId: String = ""
    ): LrclibResult = resolveWaterfall(
        candidates = LyricsQueryCleaner.buildCandidates(rawTitle, rawArtist),
        fetchFromLrclib = { cands ->
            LrclibClient.fetchLyricsForCandidates(
                candidates = cands,
                rawAlbum = rawAlbum,
                durationMs = durationMs
            )
        },
        fetchFromYtMusic = { cands ->
            YtMusicLyricsClient.fetchLyrics(
                candidates = cands,
                knownVideoId = knownYouTubeVideoId
            )
        },
        fetchFromLyricsOvh = { cands ->
            LyricsOvhClient.fetchLyrics(candidates = cands)
        }
    )

    internal suspend fun resolveWaterfall(
        candidates: List<LyricsQueryCandidate>,
        fetchFromLrclib: suspend (List<LyricsQueryCandidate>) -> LrclibResult,
        fetchFromYtMusic: suspend (List<LyricsQueryCandidate>) -> LrclibResult,
        fetchFromLyricsOvh: suspend (List<LyricsQueryCandidate>) -> LrclibResult
    ): LrclibResult {
        if (candidates.isEmpty()) return LrclibResult.NotFound

        var bestPlainFallback: LrclibResult.Found? = null
        var anyError: LrclibResult.Error? = null
        var sawNotFound = false

        suspend fun runStep(call: suspend (List<LyricsQueryCandidate>) -> LrclibResult): LrclibResult.Found? {
            return when (
                val res = try {
                    call(candidates)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    LrclibResult.Error("Couldn't reach lyrics service.")
                }
            ) {
                is LrclibResult.Found -> {
                    if (res.isSynced) {
                        res
                    } else {
                        if (bestPlainFallback == null) bestPlainFallback = res
                        null
                    }
                }
                is LrclibResult.NotFound -> {
                    sawNotFound = true
                    null
                }
                is LrclibResult.Error -> {
                    if (anyError == null) anyError = res
                    null
                }
            }
        }

        // 1. LRCLIB (primary synced source)
        runStep(fetchFromLrclib)?.let { return it }

        // 2. YouTube Music InnerTube (supports timed synced + regional/new plain lyrics)
        runStep(fetchFromYtMusic)?.let { return it }

        // 3. lyrics.ovh (final plain fallback only if no plain lyrics held yet)
        if (bestPlainFallback == null) {
            runStep(fetchFromLyricsOvh)?.let { return it }
        }

        return bestPlainFallback
            ?: if (sawNotFound) LrclibResult.NotFound
            else anyError ?: LrclibResult.NotFound
    }
}
