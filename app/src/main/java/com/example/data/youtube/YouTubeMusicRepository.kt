package com.example.data.youtube

import com.example.update.OtaConfigManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keyless YouTube music search & related-tracks repository backed solely by
 * [NewPipeYouTubeClient] (NewPipeExtractor) with in-memory TTL caching.
 */
object YouTubeMusicRepository {

    private const val DEFAULT_REGION_CODE = "IN"
    private val activeRegionCode: String
        get() = OtaConfigManager.current.youtubeRegionCode.ifBlank { DEFAULT_REGION_CODE }
    private const val SEARCH_CACHE_TTL_MS = 10 * 60 * 1000L
    private const val RELATED_CACHE_TTL_MS = 15 * 60 * 1000L
    private const val PREVIEW_URL_CACHE_TTL_MS = 10 * 60 * 1000L
    private const val MAX_CACHE_ENTRIES = 60

    private data class CacheEntry<T>(val timestampMs: Long, val value: T)

    private val searchCache = LinkedHashMap<String, CacheEntry<YouTubeSearchPage>>(32, 0.75f, true)
    private val relatedCache = LinkedHashMap<String, CacheEntry<YouTubeRelatedContent>>(20, 0.75f, true)
    private val previewUrlCache = LinkedHashMap<String, CacheEntry<List<String>>>(32, 0.75f, true)
    private val playableMediaCache =
        LinkedHashMap<String, CacheEntry<NewPipeYouTubeClient.ExtractedPlayableMedia>>(24, 0.75f, true)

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
                    val firstKey = searchCache.keys.firstOrNull()
                    if (firstKey != null) searchCache.remove(firstKey)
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
                        val firstKey = relatedCache.keys.firstOrNull()
                        if (firstKey != null) relatedCache.remove(firstKey)
                    }
                }
            }
            result
        }

    fun evictPreviewUrls(videoId: String) {
        synchronized(previewUrlCache) {
            previewUrlCache.remove(videoId)
        }
        synchronized(playableMediaCache) {
            playableMediaCache.remove(videoId)
        }
    }

    fun clearAllCaches() {
        synchronized(searchCache) { searchCache.clear() }
        synchronized(relatedCache) { relatedCache.clear() }
        synchronized(previewUrlCache) { previewUrlCache.clear() }
        synchronized(playableMediaCache) { playableMediaCache.clear() }
    }

    internal suspend fun extractPlayableStreams(
        track: YouTubeTrack,
        forceRefresh: Boolean = false
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            synchronized(playableMediaCache) {
                val cached = playableMediaCache[track.videoId]
                if (cached != null && System.currentTimeMillis() - cached.timestampMs < PREVIEW_URL_CACHE_TTL_MS) {
                    return@withContext YouTubeApiResult.Success(cached.value)
                }
            }
        }
        val result = NewPipeYouTubeClient.extractPlayableStreams(track, activeRegionCode)
        if (result is YouTubeApiResult.Success) {
            synchronized(playableMediaCache) {
                playableMediaCache[track.videoId] = CacheEntry(System.currentTimeMillis(), result.data)
                if (playableMediaCache.size > MAX_CACHE_ENTRIES) {
                    val firstKey = playableMediaCache.keys.firstOrNull()
                    if (firstKey != null) playableMediaCache.remove(firstKey)
                }
            }
            val urls = result.data.audioCandidates.mapNotNull { candidate ->
                when (candidate) {
                    is NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly -> candidate.url
                    is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo -> candidate.url
                    is NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged -> candidate.audioUrl
                }
            }.distinct()
            if (urls.isNotEmpty()) {
                synchronized(previewUrlCache) {
                    previewUrlCache[track.videoId] = CacheEntry(System.currentTimeMillis(), urls)
                }
            }
        }
        result
    }

    suspend fun extractAudioStreamUrls(
        track: YouTubeTrack,
        forceRefresh: Boolean = false
    ): YouTubeApiResult<List<String>> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            synchronized(previewUrlCache) {
                val cached = previewUrlCache[track.videoId]
                if (cached != null && System.currentTimeMillis() - cached.timestampMs < PREVIEW_URL_CACHE_TTL_MS) {
                    return@withContext YouTubeApiResult.Success(cached.value)
                }
            }
        }
        when (val mediaRes = extractPlayableStreams(track, forceRefresh)) {
            is YouTubeApiResult.Success -> {
                val urls = mediaRes.data.audioCandidates.mapNotNull { candidate ->
                    when (candidate) {
                        is NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly -> candidate.url
                        is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo -> candidate.url
                        is NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged -> candidate.audioUrl
                    }
                }.distinct()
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
