package com.example.data.youtube

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Keyless YouTube search and related-tracks client powered by NewPipeExtractor.
 * Supports initial search, continuation pagination, video metadata, and related songs
 * without requiring any YouTube Data API v3 key.
 */
internal object NewPipeYouTubeClient {

    private data class StoredPage(
        val query: String,
        val region: String,
        val page: Page
    )

    private const val MAX_STORED_PAGES = 40
    private const val MAX_SONG_DURATION_SEC = 600L // 10 minutes max for song category
    private const val STREAM_INFO_CACHE_TTL_MS = 90_000L
    private const val MAX_STREAM_INFO_CACHE = 16

    private val nonSongTitleRegex = Regex(
        pattern = """\b(cricket|ipl|world\s*cup|t20|odi|test\s*match|live\s*score|full\s*match|match\s*highlights|highlights|football\s*match|soccer\s*match|podcast|interview|vlog|documentary|tutorial|how\s*to|gameplay|walkthrough|playthrough|compilation|non[\s-]*stop|jukebox|full\s*album|episode|ep\s*\.?\s*\d+|stand[\s-]*up|unboxing|tech\s*review|product\s*review|movie\s*review|news|bulletin|explained|reaction|trailer|teaser|[1-9]\d*\s*(?:hr|hrs|hour|hours))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val nonSongChannelRegex = Regex(
        pattern = """\b(cricket|sports|news|podcast|gaming|vlog|espncricinfo|star\s*sports|icc|bcci|cricbuzz|ndtv|aaj\s*tak|cnn|bbc)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private data class CachedStreamInfo(val timestampMs: Long, val info: StreamInfo)

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var initializedRegion: String? = null
    @Volatile
    private var poTokenProvider: WebClientPoTokenProvider? = null
    private val initLock = Any()

    private val tokenCounter = AtomicLong(1L)
    private val pageStore = LinkedHashMap<String, StoredPage>(24, 0.75f, true)
    private val streamInfoCache = LinkedHashMap<String, CachedStreamInfo>(16, 0.75f, true)
    private val streamInfoLocks = HashMap<String, Any>()

    private fun getStreamInfo(
        videoId: String,
        watchUrl: String,
        forceRefresh: Boolean = false
    ): StreamInfo {
        if (!forceRefresh) {
            synchronized(streamInfoCache) {
                val cached = streamInfoCache[videoId]
                if (cached != null && System.currentTimeMillis() - cached.timestampMs < STREAM_INFO_CACHE_TTL_MS) {
                    return cached.info
                }
            }
        }
        val lock = synchronized(streamInfoLocks) {
            streamInfoLocks.getOrPut(videoId) { Any() }
        }
        return synchronized(lock) {
            if (!forceRefresh) {
                synchronized(streamInfoCache) {
                    val cached = streamInfoCache[videoId]
                    if (cached != null && System.currentTimeMillis() - cached.timestampMs < STREAM_INFO_CACHE_TTL_MS) {
                        return@synchronized cached.info
                    }
                }
            }
            val fresh = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
            synchronized(streamInfoCache) {
                streamInfoCache[videoId] = CachedStreamInfo(System.currentTimeMillis(), fresh)
                while (streamInfoCache.size > MAX_STREAM_INFO_CACHE) {
                    val eldest = streamInfoCache.keys.firstOrNull() ?: break
                    streamInfoCache.remove(eldest)
                }
            }
            fresh
        }
    }

    private fun isLikelySong(item: StreamInfoItem): Boolean {
        if (item.streamType != StreamType.VIDEO_STREAM) return false
        val durationSec = item.duration
        // Exclude videos longer than 10 minutes (e.g. compilations, matches, podcasts, vlogs)
        if (durationSec > MAX_SONG_DURATION_SEC) return false
        val title = item.name.orEmpty().trim()
        val channel = item.uploaderName.orEmpty().trim()
        if (title.isBlank()) return false
        if (nonSongTitleRegex.containsMatchIn(title)) return false
        if (channel.isNotBlank() && nonSongChannelRegex.containsMatchIn(channel)) {
            // Allow channel only if title explicitly marks music/song/audio/remix
            val explicitMusic = title.contains("song", ignoreCase = true) ||
                title.contains("audio", ignoreCase = true) ||
                title.contains("music", ignoreCase = true) ||
                title.contains("remix", ignoreCase = true) ||
                title.contains("cover", ignoreCase = true) ||
                title.contains("lyrics", ignoreCase = true)
            if (!explicitMusic) return false
        }
        return true
    }

    fun clearStreamInfoCache() {
        synchronized(streamInfoCache) { streamInfoCache.clear() }
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        YouTubeSessionStore.init(appCtx)
        synchronized(initLock) {
            if (poTokenProvider == null) {
                val provider = WebClientPoTokenProvider(appCtx)
                poTokenProvider = provider
                YoutubeStreamExtractor.setPoTokenProvider(provider)
            }
        }
    }

    fun invalidatePoTokenCache() {
        poTokenProvider?.invalidateCache() ?: YouTubeSessionStore.invalidatePoTokenCache()
    }

    fun warmPoTokenInBackground(videoId: String = "") {
        poTokenProvider?.triggerBackgroundWarmup(videoId)
    }

    private fun ensureInitialized(regionCode: String) {
        val normalized = regionCode.trim().uppercase().ifBlank { "IN" }
        if (initializedRegion == normalized) return
        synchronized(initLock) {
            if (initializedRegion == normalized) return
            val localization = Localization("en", normalized)
            val country = ContentCountry(normalized)
            val downloader = NewPipeOkHttpDownloader(
                client = okHttpClient,
                onAuthOrTokenInvalidated = { invalidatePoTokenCache() }
            )
            NewPipe.init(downloader, localization, country)
            poTokenProvider?.let { YoutubeStreamExtractor.setPoTokenProvider(it) }
            initializedRegion = normalized
        }
    }

    fun search(
        query: String,
        regionCode: String,
        pageToken: String? = null
    ): YouTubeApiResult<YouTubeSearchPage> {
        return try {
            ensureInitialized(regionCode)
            val service = ServiceList.YouTube
            val qh = service.searchQHFactory.fromQuery(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                ""
            )

            val rawItems: List<StreamInfoItem>
            val nextPage: Page?

            if (pageToken.isNullOrBlank()) {
                val info = SearchInfo.getInfo(service, qh)
                rawItems = info.relatedItems.filterIsInstance<StreamInfoItem>()
                nextPage = if (info.hasNextPage()) info.nextPage else null
            } else {
                val stored = synchronized(pageStore) { pageStore[pageToken] }
                    ?: return YouTubeApiResult.Error("Search page expired. Retry to load fresh results.")
                val more = SearchInfo.getMoreItems(service, qh, stored.page)
                rawItems = more.items.filterIsInstance<StreamInfoItem>()
                nextPage = if (more.hasNextPage()) more.nextPage else null
            }

            val tracks = rawItems
                .filter { isLikelySong(it) }
                .mapNotNull { mapStreamItem(it) }
                .distinctBy { it.videoId }

            val nextToken = nextPage?.let { storePage(query, regionCode, it) }

            YouTubeApiResult.Success(
                YouTubeSearchPage(
                    items = tracks,
                    nextPageToken = nextToken,
                    totalResults = tracks.size
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: ReCaptchaException) {
            YouTubeApiResult.Error("YouTube temporarily requested verification. Try again in a moment.")
        } catch (e: Exception) {
            YouTubeApiResult.Error(
                e.localizedMessage
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "YouTube search failed: $it" }
                    ?: "Unable to reach YouTube. Check your internet connection."
            )
        }
    }

    fun fetchRelated(
        track: YouTubeTrack,
        regionCode: String
    ): YouTubeApiResult<YouTubeRelatedContent> {
        return try {
            ensureInitialized(regionCode)
            val info = getStreamInfo(track.videoId, track.watchUrl, forceRefresh = false)
            val relatedTracks = mutableListOf<YouTubeTrack>()
            val relatedPlaylists = mutableListOf<YouTubePlaylistItem>()

            for (item in info.relatedItems) {
                when (item) {
                    is StreamInfoItem -> {
                        if (!isLikelySong(item)) continue
                        val mapped = mapStreamItem(item) ?: continue
                        if (mapped.videoId != track.videoId) {
                            relatedTracks.add(mapped)
                        }
                    }
                    is PlaylistInfoItem -> {
                        val pid = extractPlaylistId(item.url)
                        if (pid.isBlank()) continue
                        relatedPlaylists.add(
                            YouTubePlaylistItem(
                                playlistId = pid,
                                title = item.name.orEmpty().trim(),
                                channelTitle = item.uploaderName.orEmpty().trim(),
                                thumbnailUrl = pickBestThumbnail(item.thumbnails)
                            )
                        )
                    }
                }
            }

            val deduped = relatedTracks.distinctBy { it.videoId }
            val normalizedArtist = track.channelTitle
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .lowercase()

            val sameArtist = deduped.filter {
                normalizedArtist.isNotBlank() && it.channelTitle.lowercase().contains(normalizedArtist)
            }.take(8)
            val officialAudio = deduped.filter { it.isOfficialAudio }.take(6)
            val remixesAndCovers = deduped.filter { it.isRemix || it.isCover }.take(6)
            val usedIds = (sameArtist + officialAudio + remixesAndCovers).mapTo(HashSet()) { it.videoId }
            val similarSongs = deduped.filterNot { it.videoId in usedIds }.ifEmpty { deduped }.take(10)

            YouTubeApiResult.Success(
                YouTubeRelatedContent(
                    sameArtist = sameArtist,
                    similarSongs = similarSongs,
                    officialAudio = officialAudio,
                    remixesAndCovers = remixesAndCovers,
                    playlists = relatedPlaylists.distinctBy { it.playlistId }.take(5)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: ReCaptchaException) {
            YouTubeApiResult.Error("YouTube temporarily requested verification for related songs.")
        } catch (_: Exception) {
            YouTubeApiResult.Error("Couldn't load related songs right now.")
        }
    }

    /**
     * Playable stream candidate extracted directly by NewPipeExtractor for native Media3/ExoPlayer playback.
     */
    sealed interface PlayableStreamCandidate {
        val label: String

        data class AudioOnly(
            val url: String,
            val mimeType: String,
            val bitrateKbps: Int,
            override val label: String
        ) : PlayableStreamCandidate

        data class AdaptiveMerged(
            val videoUrl: String,
            val audioUrl: String,
            val height: Int,
            override val label: String
        ) : PlayableStreamCandidate

        data class MuxedVideo(
            val url: String,
            val height: Int,
            override val label: String
        ) : PlayableStreamCandidate
    }

    data class ExtractedPlayableMedia(
        val audioCandidates: List<PlayableStreamCandidate>,
        val videoCandidates: List<PlayableStreamCandidate>,
        val durationSec: Float
    )

    /**
     * Extracts direct HTTP(S) audio-only streams, adaptive video+audio pairs (for Media3 MergingMediaSource),
     * and muxed progressive fallbacks without using YouTube's restricted WebView iframe embed.
     */
    fun extractPlayableStreams(
        track: YouTubeTrack,
        regionCode: String,
        forceRefresh: Boolean = false
    ): YouTubeApiResult<ExtractedPlayableMedia> {
        return try {
            ensureInitialized(regionCode)
            val info = getStreamInfo(track.videoId, track.watchUrl, forceRefresh = forceRefresh)
            val audioStreams = info.audioStreams
                .filter { it.content.startsWith("http", ignoreCase = true) }

            val aacStreams = audioStreams
                .filter {
                    val mime = it.format?.mimeType.orEmpty().lowercase()
                    mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")
                }
                .sortedByDescending { it.averageBitrate.coerceAtLeast(0) }

            val otherAudioStreams = audioStreams
                .filterNot { it in aacStreams }
                .sortedByDescending { it.averageBitrate.coerceAtLeast(0) }

            val orderedAudio = (aacStreams + otherAudioStreams)
            val bestAudioForMerge = aacStreams.firstOrNull() ?: otherAudioStreams.firstOrNull()

            // Progressive muxed video+audio streams (universal fallback)
            val muxedStreams = info.videoStreams
                .filter { !it.isVideoOnly && it.content.startsWith("http", ignoreCase = true) }
                .sortedBy {
                    val h = it.height.takeIf { v -> v > 0 } ?: 720
                    kotlin.math.abs(h - 480)
                }

            // Adaptive video-only streams paired with best audio stream via Media3 MergingMediaSource
            val adaptiveVideoOnly = info.videoOnlyStreams
                .filter { it.content.startsWith("http", ignoreCase = true) }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                        val mime = it.format?.mimeType.orEmpty().lowercase()
                        mime.contains("mp4") || mime.contains("avc")
                    }.thenBy {
                        val h = it.height.takeIf { v -> v > 0 } ?: 720
                        kotlin.math.abs(h - 480)
                    }
                )

            val audioCandidates = buildList {
                orderedAudio.forEach { stream ->
                    val mime = stream.format?.mimeType.orEmpty().ifBlank { "audio/mp4" }
                    val kbps = stream.averageBitrate.coerceAtLeast(0)
                    val codecLabel = when {
                        mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) -> "AAC"
                        mime.contains("opus", ignoreCase = true) || mime.contains("webm", ignoreCase = true) -> "Opus"
                        else -> "Audio"
                    }
                    val label = if (kbps > 0) "$codecLabel · ${kbps}k" else codecLabel
                    add(PlayableStreamCandidate.AudioOnly(stream.content, mime, kbps, label))
                }
                muxedStreams.forEach { stream ->
                    val h = stream.height.takeIf { it > 0 } ?: 0
                    val label = if (h > 0) "${h}p Stream" else "Progressive Stream"
                    add(PlayableStreamCandidate.MuxedVideo(stream.content, h, label))
                }
            }.distinctBy {
                when (it) {
                    is PlayableStreamCandidate.AudioOnly -> "a:${it.url}"
                    is PlayableStreamCandidate.MuxedVideo -> "m:${it.url}"
                    is PlayableStreamCandidate.AdaptiveMerged -> "am:${it.videoUrl}:${it.audioUrl}"
                }
            }

            val videoCandidates = buildList {
                if (bestAudioForMerge != null) {
                    adaptiveVideoOnly
                        .filter { it.height in 144..1080 || it.height <= 0 }
                        .take(5)
                        .forEach { v ->
                            val h = v.height.takeIf { it > 0 } ?: 0
                            val label = if (h > 0) "${h}p · Adaptive" else "Adaptive Video"
                            add(
                                PlayableStreamCandidate.AdaptiveMerged(
                                    videoUrl = v.content,
                                    audioUrl = bestAudioForMerge.content,
                                    height = h,
                                    label = label
                                )
                            )
                        }
                }
                muxedStreams.forEach { stream ->
                    val h = stream.height.takeIf { it > 0 } ?: 0
                    val label = if (h > 0) "${h}p · Video" else "Video Stream"
                    add(PlayableStreamCandidate.MuxedVideo(stream.content, h, label))
                }
            }

            if (audioCandidates.isEmpty() && videoCandidates.isEmpty()) {
                return YouTubeApiResult.Error("No playable stream found for this track.")
            }

            YouTubeApiResult.Success(
                ExtractedPlayableMedia(
                    audioCandidates = audioCandidates,
                    videoCandidates = videoCandidates.ifEmpty { audioCandidates },
                    durationSec = info.duration.takeIf { it > 0L }?.toFloat() ?: 0f
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: ReCaptchaException) {
            invalidatePoTokenCache()
            YouTubeApiResult.Error(
                message = "YouTube requested verification. Sign in to YouTube or retry in a moment.",
                isLoginRequired = true
            )
        } catch (e: Exception) {
            val rawMsg = e.localizedMessage?.trim().orEmpty()
            val loginRequired = isLoginRequiredMessage(rawMsg)
            if (loginRequired || rawMsg.contains("403")) {
                invalidatePoTokenCache()
            }
            val friendlyMsg = if (loginRequired) {
                "YouTube requires sign-in for this track (LOGIN_REQUIRED). Tap Sign in to YouTube to continue."
            } else {
                rawMsg.take(120).takeIf { it.isNotBlank() }
                    ?: "Couldn't extract a playable stream for this track."
            }
            YouTubeApiResult.Error(
                message = friendlyMsg,
                isLoginRequired = loginRequired
            )
        }
    }

    internal fun isLoginRequiredMessage(msg: String?): Boolean {
        if (msg.isNullOrBlank()) return false
        val lower = msg.lowercase()
        return lower.contains("login_required") ||
            lower.contains("sign in to confirm") ||
            lower.contains("sign in to watch") ||
            lower.contains("not a bot") ||
            lower.contains("age-restricted") ||
            lower.contains("age restricted") ||
            lower.contains("authentication required")
    }

    /**
     * Resolves a prioritized list of direct HTTP(S) audio stream URLs for fast in-row previews.
     * Order: M4A/AAC, other audio-only streams (Opus/WebM), then muxed video streams.
     */
    fun extractAudioStreamUrls(
        track: YouTubeTrack,
        regionCode: String
    ): YouTubeApiResult<List<String>> {
        return when (val res = extractPlayableStreams(track, regionCode)) {
            is YouTubeApiResult.Success -> {
                val urls = res.data.audioCandidates.mapNotNull { candidate ->
                    when (candidate) {
                        is PlayableStreamCandidate.AudioOnly -> candidate.url
                        is PlayableStreamCandidate.MuxedVideo -> candidate.url
                        is PlayableStreamCandidate.AdaptiveMerged -> candidate.audioUrl
                    }
                }.distinct()
                if (urls.isEmpty()) {
                    YouTubeApiResult.Error("No playable audio preview available for this track.")
                } else {
                    YouTubeApiResult.Success(urls)
                }
            }
            is YouTubeApiResult.Error -> res
        }
    }

    private fun storePage(query: String, region: String, page: Page): String {
        val token = "np_${tokenCounter.getAndIncrement()}"
        synchronized(pageStore) {
            pageStore[token] = StoredPage(query = query, region = region, page = page)
            if (pageStore.size > MAX_STORED_PAGES) {
                val eldest = pageStore.keys.firstOrNull()
                if (eldest != null) pageStore.remove(eldest)
            }
        }
        return token
    }

    private fun mapStreamItem(item: StreamInfoItem): YouTubeTrack? {
        val url = item.url ?: return null
        val videoId = extractVideoId(url) ?: return null
        if (!YouTubeMusicRepository.isValidVideoId(videoId)) return null

        val durationMs = item.duration.takeIf { it > 0L }?.times(1000L) ?: 0L
        val title = item.name.orEmpty().trim()
        val channel = item.uploaderName.orEmpty().trim()
        val thumb = pickBestThumbnail(item.thumbnails).ifBlank {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }
        val views = item.viewCount.takeIf { it > 0L } ?: 0L
        val publishedAt = item.textualUploadDate.orEmpty().trim()

        return YouTubeMusicRepository.createClassifiedTrack(
            videoId = videoId,
            title = title,
            channel = channel,
            thumb = thumb,
            publishedAt = publishedAt
        ).copy(
            durationMs = durationMs,
            durationFormatted = YouTubeMusicRepository.formatDuration(durationMs),
            viewCount = views,
            embeddable = true
        )
    }

    private fun pickBestThumbnail(images: List<Image>?): String {
        if (images.isNullOrEmpty()) return ""
        return images
            .filter { it.url.isNotBlank() }
            .maxByOrNull { image ->
                when (image.estimatedResolutionLevel) {
                    Image.ResolutionLevel.HIGH -> 3_000_000 + image.width
                    Image.ResolutionLevel.MEDIUM -> 2_000_000 + image.width
                    Image.ResolutionLevel.LOW -> 1_000_000 + image.width
                    else -> image.width.coerceAtLeast(0)
                }
            }
            ?.url
            .orEmpty()
    }

    private fun extractVideoId(rawUrl: String): String? {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }?.let { return it }
        val host = uri.host.orEmpty().lowercase()
        val segments = uri.pathSegments.orEmpty()
        return when {
            host.contains("youtu.be") && segments.isNotEmpty() -> segments.first()
            segments.size >= 2 && (segments[0] == "shorts" || segments[0] == "embed" || segments[0] == "live") -> segments[1]
            else -> null
        }
    }

    private fun extractPlaylistId(rawUrl: String): String {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return ""
        return uri.getQueryParameter("list").orEmpty().trim()
    }
}
