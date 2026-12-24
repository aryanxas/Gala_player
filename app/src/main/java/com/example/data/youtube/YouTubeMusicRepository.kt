package com.example.data.youtube

import android.content.Context
import com.example.update.OtaConfigManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Keyless YouTube music search & related-tracks repository.
 *
 * Stream extraction uses a resilient hybrid stack:
 *   1. [YoutubeDlStreamExtractor] (yt-dlp signed/android clients) — poToken-free, primary when healthy.
 *   2. [NewPipeYouTubeClient] (NewPipeExtractor WEB client) — automatic fallback (and primary for
 *      30s previews or when yt-dlp's circuit breaker is open).
 *
 * Features:
 * - Per-videoId in-flight deduplication so concurrent callers share one extraction.
 * - Background prefetching of the top search result (`prefetchTopTrack`).
 * - 10-min hot cache TTL + 4-hour hard CDN URL expiration pruning.
 */
object YouTubeMusicRepository {

    private const val DEFAULT_REGION_CODE = "IN"
    private val activeRegionCode: String
        get() = OtaConfigManager.current.youtubeRegionCode.ifBlank { DEFAULT_REGION_CODE }
    private const val SEARCH_CACHE_TTL_MS = 10 * 60 * 1000L
    private const val RELATED_CACHE_TTL_MS = 15 * 60 * 1000L
    private const val PREVIEW_URL_CACHE_TTL_MS = YouTubeErrorMapper.HOT_CACHE_TTL_MS
    private const val MAX_CACHE_ENTRIES = 60

    private const val ENGINE_YTDL = 0
    private const val ENGINE_NEWPIPE = 1

    private lateinit var appContext: Context
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private data class CacheEntry<T>(val timestampMs: Long, val value: T)

    private val searchCache = LinkedHashMap<String, CacheEntry<YouTubeSearchPage>>(32, 0.75f, true)
    private val relatedCache = LinkedHashMap<String, CacheEntry<YouTubeRelatedContent>>(20, 0.75f, true)
    private val previewUrlCache = LinkedHashMap<String, CacheEntry<List<String>>>(32, 0.75f, true)
    private val playableMediaCache =
        LinkedHashMap<String, CacheEntry<NewPipeYouTubeClient.ExtractedPlayableMedia>>(24, 0.75f, true)

    private val inFlightExtractions =
        ConcurrentHashMap<String, Deferred<YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia>>>()

    private val videoIdRegex = Regex("^[a-zA-Z0-9_-]{6,20}$")

    fun isValidVideoId(id: String): Boolean = videoIdRegex.matches(id)

    suspend fun searchMusic(
        rawQuery: String,
        pageToken: String? = null,
        maxResults: Int = 15
    ): YouTubeApiResult<YouTubeSearchPage> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isBlank()) {
            return@withContext YouTubeApiResult.Success(YouTubeSearchPage(emptyList(), null, 0))
        }

        val region = activeRegionCode
        val cacheKey = "${query.lowercase()}|$region|${pageToken.orEmpty()}|$maxResults"
        synchronized(searchCache) {
            val cached = searchCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.timestampMs < SEARCH_CACHE_TTL_MS) {
                return@withContext YouTubeApiResult.Success(cached.value)
            }
        }

        val result = NewPipeYouTubeClient.search(query, region, pageToken)
        if (result is YouTubeApiResult.Success) {
            synchronized(searchCache) {
                searchCache[cacheKey] = CacheEntry(System.currentTimeMillis(), result.data)
                if (searchCache.size > MAX_CACHE_ENTRIES) {
                    searchCache.keys.firstOrNull()?.let { searchCache.remove(it) }
                }
            }
        }
        result
    }

    suspend fun fetchRelated(track: YouTubeTrack): YouTubeApiResult<YouTubeRelatedContent> =
        withContext(Dispatchers.IO) {
            synchronized(relatedCache) {
                val cached = relatedCache[track.videoId]
                if (cached != null && System.currentTimeMillis() - cached.timestampMs < RELATED_CACHE_TTL_MS) {
                    return@withContext YouTubeApiResult.Success(cached.value)
                }
            }

            val result = NewPipeYouTubeClient.fetchRelated(track, activeRegionCode)
            if (result is YouTubeApiResult.Success) {
                synchronized(relatedCache) {
                    relatedCache[track.videoId] = CacheEntry(System.currentTimeMillis(), result.data)
                    if (relatedCache.size > MAX_CACHE_ENTRIES) {
                        relatedCache.keys.firstOrNull()?.let { relatedCache.remove(it) }
                    }
                }
            }
            result
        }

    fun getCachedPreviewUrls(videoId: String): List<String>? {
        val now = System.currentTimeMillis()
        return synchronized(previewUrlCache) {
            pruneExpiredCdnEntries(previewUrlCache, now)
            previewUrlCache[videoId]?.value
        }
    }

    fun evictPreviewUrls(videoId: String) {
        synchronized(previewUrlCache) { previewUrlCache.remove(videoId) }
        synchronized(playableMediaCache) { playableMediaCache.remove(videoId) }
    }

    fun clearAllCaches() {
        synchronized(searchCache) { searchCache.clear() }
        synchronized(relatedCache) { relatedCache.clear() }
        synchronized(previewUrlCache) { previewUrlCache.clear() }
        synchronized(playableMediaCache) { playableMediaCache.clear() }
    }

    /**
     * Silently warms the stream extraction cache for the top search result while the user
     * is still browsing the list. Uses in-flight dedup so tapping it immediately shares the work.
     */
    fun prefetchTopTrack(track: YouTubeTrack) {
        if (!::appContext.isInitialized || !isValidVideoId(track.videoId)) return
        val now = System.currentTimeMillis()
        val alreadyCached = synchronized(playableMediaCache) {
            pruneExpiredCdnEntries(playableMediaCache, now)
            playableMediaCache.containsKey(track.videoId)
        }
        if (alreadyCached || inFlightExtractions.containsKey(track.videoId)) return
        repoScope.launch {
            extractPlayableStreams(track, forceRefresh = false, preferYtDlp = YoutubeDlStreamExtractor.isHealthy())
        }
    }

    internal suspend fun extractPlayableStreams(
        track: YouTubeTrack,
        forceRefresh: Boolean = false,
        preferYtDlp: Boolean = true
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            synchronized(playableMediaCache) {
                pruneExpiredCdnEntries(playableMediaCache, now)
                playableMediaCache[track.videoId]?.let { cached ->
                    return@withContext YouTubeApiResult.Success(cached.value)
                }
            }
        }

        // Per-videoId in-flight dedup (bypassed only when forceRefresh explicitly requests a fresh pull).
        if (!forceRefresh) {
            inFlightExtractions[track.videoId]?.let { existing ->
                return@withContext existing.await()
            }
        }

        val deferred = repoScope.async {
            runEngineChain(track, forceRefresh, preferYtDlp)
        }
        val registered = inFlightExtractions.putIfAbsent(track.videoId, deferred)
        if (registered != null && !forceRefresh) {
            deferred.cancel()
            return@withContext registered.await()
        }

        try {
            deferred.await()
        } finally {
            inFlightExtractions.remove(track.videoId, deferred)
        }
    }

    private suspend fun runEngineChain(
        track: YouTubeTrack,
        forceRefresh: Boolean,
        preferYtDlp: Boolean
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> {
        val useYtDlpFirst = preferYtDlp && YoutubeDlStreamExtractor.isHealthy()
        val order = if (useYtDlpFirst) {
            listOf(ENGINE_YTDL, ENGINE_NEWPIPE)
        } else {
            listOf(ENGINE_NEWPIPE, ENGINE_YTDL)
        }

        var lastError: YouTubeApiResult.Error? = null

        for (engine in order) {
            val result: YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> = when (engine) {
                ENGINE_YTDL -> {
                    if (!::appContext.isInitialized ||
                        YoutubeDlStreamExtractor.shouldSkip(track.videoId, forceRefresh)
                    ) {
                        continue
                    }
                    YoutubeDlStreamExtractor.extractPlayableStreams(appContext, track, forceRefresh)
                }
                else -> NewPipeYouTubeClient.extractPlayableStreams(track, activeRegionCode)
            }
            if (result is YouTubeApiResult.Success) {
                cacheExtracted(track, result.data)
                return result
            }
            if (result is YouTubeApiResult.Error) {
                val isLogin = result.isLoginRequired ||
                    YouTubeErrorMapper.isBotOrAuthError(result.message) ||
                    (lastError?.isLoginRequired == true)
                lastError = result.copy(isLoginRequired = isLogin)
            }
        }

        return lastError ?: YouTubeApiResult.Error(
            message = "Couldn't load stream right now. Tap Retry to try again.",
            isLoginRequired = false
        )
    }

    private fun <T> pruneExpiredCdnEntries(map: LinkedHashMap<String, CacheEntry<T>>, nowMs: Long) {
        val iter = map.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next().value
            if (YouTubeErrorMapper.isCacheExpired(entry.timestampMs, nowMs, PREVIEW_URL_CACHE_TTL_MS)) {
                iter.remove()
            }
        }
    }

    private fun cacheExtracted(
        track: YouTubeTrack,
        media: NewPipeYouTubeClient.ExtractedPlayableMedia
    ) {
        val now = System.currentTimeMillis()
        synchronized(playableMediaCache) {
            pruneExpiredCdnEntries(playableMediaCache, now)
            playableMediaCache[track.videoId] = CacheEntry(now, media)
            if (playableMediaCache.size > MAX_CACHE_ENTRIES) {
                playableMediaCache.keys.firstOrNull()?.let { playableMediaCache.remove(it) }
            }
        }
        val urls = extractAudioUrls(media)
        if (urls.isNotEmpty()) {
            synchronized(previewUrlCache) {
                pruneExpiredCdnEntries(previewUrlCache, now)
                previewUrlCache[track.videoId] = CacheEntry(now, urls)
                if (previewUrlCache.size > MAX_CACHE_ENTRIES) {
                    previewUrlCache.keys.firstOrNull()?.let { previewUrlCache.remove(it) }
                }
            }
        }
    }

    private fun extractAudioUrls(media: NewPipeYouTubeClient.ExtractedPlayableMedia): List<String> =
        media.audioCandidates.mapNotNull { candidate ->
            when (candidate) {
                is NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly -> candidate.url
                is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo -> candidate.url
                is NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged -> candidate.audioUrl
            }
        }.distinct()

    suspend fun extractAudioStreamUrls(
        track: YouTubeTrack,
        forceRefresh: Boolean = false
    ): YouTubeApiResult<List<String>> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            getCachedPreviewUrls(track.videoId)?.let { cached ->
                return@withContext YouTubeApiResult.Success(cached)
            }
        }
        when (val mediaRes = extractPlayableStreams(track, forceRefresh, preferYtDlp = false)) {
            is YouTubeApiResult.Success -> {
                val urls = extractAudioUrls(mediaRes.data)
                if (urls.isEmpty()) {
                    YouTubeApiResult.Error("No playable audio preview available for this track.")
                } else {
                    YouTubeApiResult.Success(urls)
                }
            }
            is YouTubeApiResult.Error -> mediaRes
        }
    }

    internal fun createClassifiedTrack(
        videoId: String,
        title: String,
        channel: String,
        thumb: String,
        publishedAt: String
    ): YouTubeTrack {
        val lowerTitle = title.lowercase()
        val lowerChannel = channel.lowercase()
        val isOfficialAudio = lowerTitle.contains("official audio") ||
            lowerTitle.contains("lyric video") ||
            lowerTitle.contains("lyrics") ||
            lowerChannel.endsWith("- topic")
        val isMusicVideo = lowerTitle.contains("official video") ||
            lowerTitle.contains("official music video") ||
            lowerTitle.contains("music video") ||
            lowerTitle.contains("full video")
        val isRemix = lowerTitle.contains("remix") || lowerTitle.contains("flip") ||
            lowerTitle.contains("mashup") || lowerTitle.contains("slowed") || lowerTitle.contains("lofi")
        val isCover = lowerTitle.contains("cover") || lowerTitle.contains("acoustic") ||
            lowerTitle.contains("unplugged") || lowerTitle.contains("reprise")

        return YouTubeTrack(
            videoId = videoId,
            title = title,
            channelTitle = channel,
            thumbnailUrl = thumb,
            publishedAt = publishedAt,
            isOfficialAudio = isOfficialAudio,
            isMusicVideo = isMusicVideo,
            isRemix = isRemix,
            isCover = isCover
        )
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = durationMs / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun formatViews(views: Long): String {
        if (views <= 0L) return ""
        return when {
            views >= 1_000_000_000L -> "%.1fB views".format(views / 1_000_000_000.0)
            views >= 1_000_000L -> "%.1fM views".format(views / 1_000_000.0)
            views >= 1_000L -> "%.1fK views".format(views / 1_000.0)
            else -> "$views views"
        }
    }
}
