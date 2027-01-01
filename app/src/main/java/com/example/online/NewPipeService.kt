package com.example.online

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SoundCloudGoPlusContentException
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.soundcloud.SoundcloudParsingHelper
import org.schabi.newpipe.extractor.services.soundcloud.linkHandler.SoundcloudSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object NewPipeService {
    private const val TAG = "NewPipeFresh"
    private const val STREAM_RESOLVE_TIMEOUT_MS = 15_000L

    private val probeClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    // Maps YT Music Art Track / song video IDs to their resolved official YouTube Music Video IDs
    // (or to themselves when no distinct official MV was found) so Audio <-> Video toggles are instant.
    private val officialVideoIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val VARIANT_NOISE_REGEX = Regex(
        """\b(ultra|super|mega|hyper|extra|slowed|slow|sped|speed|up|fast|reverb|reverbed|8d|16d|bass|boosted|boost|remix|rmx|edit|vip|flip|bootleg|extended|ext|loop|looped|instrumental|karaoke|acapella|nightcore|daycore|live|acoustic|cover|demo|version|ver|mix|mashup|radio|official|audio|video|music|lyrics|lyric|visualizer|hd|4k|hq|feat|ft|prod|tekk|pt|part|vol)\b"""
    )
    private val BRACKETED_SEGMENT_REGEX = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^}]*\}""")
    private val PAREN_OR_BRACKET_REGEX = Regex("""\([^)]*\)|\[[^\]]*\]""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val SOUNDCLOUD_ART_SIZE_REGEX =
        Regex("""-(mini|tiny|small|badge|t67x67|large|t200x200|t300x300)\.(jpg|jpeg|png|webp)""", RegexOption.IGNORE_CASE)

    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (!NewPipeConfig.ONLINE_ENABLED) return
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(NewPipeDownloader.getInstance())
                    initialized = true
                    Log.i(TAG, "NewPipeExtractor initialized (SoundCloud)")
                }
            }
        }
    }

    /**
     * Clears the cached SoundCloud client_id inside NewPipeExtractor so the next request
     * automatically scrapes a fresh client_id from SoundCloud's web assets.
     */
    internal fun resetSoundCloudClientId() {
        runCatching {
            val field = SoundcloudParsingHelper::class.java.getDeclaredField("clientId")
            field.isAccessible = true
            field.set(null, null)
            Log.i(TAG, "Cleared cached SoundCloud client_id for refresh")
        }.onFailure {
            Log.w(TAG, "Unable to reset SoundCloud client_id: ${it.message}")
        }
    }

    private fun isAuthOrClientIdError(t: Throwable): Boolean {
        val msg = t.message.orEmpty()
        return msg.contains("401") ||
            msg.contains("403") ||
            msg.contains("Unauthorized", ignoreCase = true) ||
            msg.contains("Forbidden", ignoreCase = true) ||
            msg.contains("client_id", ignoreCase = true)
    }

    private inline fun <T> withSoundCloudClientRetry(block: () -> T): T {
        return try {
            block()
        } catch (t: Throwable) {
            if (isAuthOrClientIdError(t)) {
                resetSoundCloudClientId()
                block()
            } else {
                throw t
            }
        }
    }

    /**
     * Upscales SoundCloud sndcdn artwork thumbnails to high-resolution t500x500.
     */
    fun upscaleSoundCloudArtwork(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        if (!trimmed.contains("sndcdn.com", ignoreCase = true)) return trimmed
        return SOUNDCLOUD_ART_SIZE_REGEX.replace(trimmed) { match ->
            "-t500x500.${match.groupValues[2]}"
        }
    }

    fun isSoundCloudUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.contains("soundcloud.com/") || lower.contains("on.soundcloud.com/")
    }

    fun isYouTubeUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.contains("youtube.com/") || lower.contains("youtu.be/")
    }

    fun isSoundCloudPlaylistUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return isSoundCloudUrl(lower) && (lower.contains("/sets/") || lower.contains("/discover/sets/"))
    }

    fun isSoundCloudUserUrl(url: String): Boolean {
        if (!isSoundCloudUrl(url)) return false
        val path = url.substringAfter("soundcloud.com/", "").substringBefore("?").trim('/')
        if (path.isBlank()) return false
        val segments = path.split("/").filter { it.isNotBlank() }
        return segments.size == 1 && segments[0].lowercase() !in setOf(
            "discover", "charts", "stream", "feed", "search", "you", "upload", "settings"
        )
    }

    /**
     * Searches YouTube Music playable tracks (or resolves a pasted legacy track/playlist/user URL).
     */
    suspend fun search(
        query: String,
        service: OnlineService = OnlineService.YOUTUBE_MUSIC
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext OnlineResult.Success(emptyList())

        if (isSoundCloudUrl(trimmed)) {
            return@withContext when {
                isSoundCloudPlaylistUrl(trimmed) -> fetchSoundCloudPlaylistTracks(trimmed)
                isSoundCloudUserUrl(trimmed) -> fetchSoundCloudUserTracks(trimmed)
                else -> resolveTrackInfoFromUrl(trimmed)
            }
        }

        searchYouTubeMusic(trimmed, limit = 30)
    }

    /**
     * Fetches SoundCloud Trending ("New & hot") or Top 50 ("Top 50") charts for a specific genre.
     * Uses ServiceList.SoundCloud kiosk + SoundcloudParsingHelper with automatic client_id refresh.
     */
    suspend fun getSoundCloudCharts(
        chartKind: SoundCloudChartKind = SoundCloudChartKind.NEW_AND_HOT,
        genre: SoundCloudGenre = SoundCloudGenre.ALL_MUSIC,
        limit: Int = 25
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        ensureInitialized()
        try {
            if (chartKind == SoundCloudChartKind.NEW_AND_HOT && genre == SoundCloudGenre.ALL_MUSIC) {
                val kioskTracks = runCatching {
                    withSoundCloudClientRetry {
                        val kiosk = ServiceList.SoundCloud.kioskList.defaultKioskExtractor
                        kiosk.fetchPage()
                        kiosk.initialPage.items.toOnlineTracks(OnlineService.SOUNDCLOUD, genre.label)
                    }
                }.getOrDefault(emptyList())
                if (kioskTracks.isNotEmpty()) {
                    return@withContext OnlineResult.Success(deduplicateTracks(kioskTracks).take(limit))
                }
            }

            val chartTracks = runCatching {
                withSoundCloudClientRetry {
                    val clientId = SoundcloudParsingHelper.clientId()
                    val apiUrl = buildString {
                        append(SoundcloudParsingHelper.SOUNDCLOUD_API_V2_URL)
                        append("charts?kind=")
                        append(chartKind.apiKind)
                        append("&genre=")
                        append(genre.apiGenre)
                        append("&client_id=")
                        append(clientId)
                        append("&limit=40&linked_partitioning=1")
                    }
                    val collector = StreamInfoItemsCollector(OnlineService.SOUNDCLOUD.serviceId)
                    SoundcloudParsingHelper.getStreamsFromApi(collector, apiUrl, true)
                    collector.items.toOnlineTracks(OnlineService.SOUNDCLOUD, genre.label)
                }
            }.getOrDefault(emptyList())
            if (chartTracks.isNotEmpty()) {
                return@withContext OnlineResult.Success(deduplicateTracks(chartTracks).take(limit))
            }
        } catch (e: Exception) {
            Log.w(TAG, "SoundCloud charts fallback (${e.message})")
        }

        val fallbackTerm = when (chartKind) {
            SoundCloudChartKind.TOP_50 -> "top 50 ${genre.fallbackQuery}"
            SoundCloudChartKind.NEW_AND_HOT -> genre.fallbackQuery
        }
        return@withContext when (val res = search(fallbackTerm, OnlineService.SOUNDCLOUD)) {
            is OnlineResult.Success -> OnlineResult.Success(
                deduplicateTracks(res.data.map { it.copy(genre = if (it.genre.isBlank()) genre.label else it.genre) })
                    .take(limit)
            )
            else -> res
        }
    }

    /**
     * Searches curated SoundCloud playlists / sets with upscaled t500x500 thumbnails.
     */
    suspend fun searchSoundCloudPlaylists(
        query: String,
        limit: Int = 12
    ): OnlineResult<List<OnlinePlaylist>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val trimmed = query.trim().ifBlank { "trending playlist mix" }
        ensureInitialized()
        try {
            val playlists = withSoundCloudClientRetry {
                val extractor = ServiceList.SoundCloud.getSearchExtractor(
                    trimmed,
                    listOf(SoundcloudSearchQueryHandlerFactory.PLAYLISTS),
                    ""
                )
                extractor.fetchPage()
                extractor.initialPage.items
                    .filterIsInstance<PlaylistInfoItem>()
                    .filter { !it.url.isNullOrBlank() }
                    .map { item ->
                        OnlinePlaylist(
                            title = item.name.orEmpty(),
                            creator = item.uploaderName.orEmpty().ifBlank { "YT Music" },
                            pageUrl = item.url,
                            trackCount = item.streamCount.coerceAtLeast(0L),
                            thumbnailUrl = upscaleSoundCloudArtwork(item.thumbnails.firstOrNull()?.url.orEmpty()),
                            service = OnlineService.YOUTUBE_MUSIC
                        )
                    }
                    .distinctBy { it.pageUrl }
                    .take(limit)
            }
            OnlineResult.Success(playlists)
        } catch (e: Exception) {
            Log.w(TAG, "Playlist search failed: ${e.message}")
            OnlineResult.Error("Could not load playlists: ${e.message ?: "Error"}", e)
        }
    }

    /**
     * Fetches playable tracks from a native SoundCloud playlist / set URL.
     */
    suspend fun fetchSoundCloudPlaylistTracks(
        playlistUrl: String
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        ensureInitialized()
        try {
            val tracks = withSoundCloudClientRetry {
                val info = PlaylistInfo.getInfo(ServiceList.SoundCloud, playlistUrl)
                info.relatedItems.toOnlineTracks(OnlineService.SOUNDCLOUD)
            }
            OnlineResult.Success(tracks)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load playlist $playlistUrl: ${e.message}")
            OnlineResult.Error("Could not open playlist: ${e.message ?: "Error"}", e)
        }
    }

    /**
     * Fetches uploaded tracks from a native SoundCloud user/artist URL.
     */
    suspend fun fetchSoundCloudUserTracks(
        userUrl: String
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        ensureInitialized()
        try {
            val tracks = withSoundCloudClientRetry {
                val info = ChannelInfo.getInfo(ServiceList.SoundCloud, userUrl)
                val firstTab = info.tabs.firstOrNull()
                if (firstTab != null) {
                    val tabExtractor = ServiceList.SoundCloud.getChannelTabExtractor(firstTab)
                    tabExtractor.fetchPage()
                    tabExtractor.initialPage.items.toOnlineTracks(OnlineService.SOUNDCLOUD)
                } else {
                    emptyList()
                }
            }
            if (tracks.isNotEmpty()) {
                OnlineResult.Success(tracks)
            } else {
                val handle = userUrl.substringAfter("soundcloud.com/").substringBefore("/").substringBefore("?")
                search(handle, OnlineService.SOUNDCLOUD)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load artist $userUrl: ${e.message}")
            OnlineResult.Error("Could not open artist: ${e.message ?: "Error"}", e)
        }
    }

    private suspend fun resolveTrackInfoFromUrl(
        trackUrl: String
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        try {
            val info = withSoundCloudClientRetry {
                StreamInfo.getInfo(ServiceList.SoundCloud, trackUrl)
            }
            OnlineResult.Success(
                listOf(
                    OnlineTrack(
                        title = info.name.orEmpty(),
                        artist = info.uploaderName.orEmpty(),
                        pageUrl = info.url.ifBlank { trackUrl },
                        durationSeconds = info.duration.coerceAtLeast(0L),
                        thumbnailUrl = upscaleSoundCloudArtwork(info.thumbnails.firstOrNull()?.url.orEmpty()),
                        service = OnlineService.SOUNDCLOUD,
                        viewCount = info.viewCount,
                        genre = info.category.orEmpty(),
                        uploaderUrl = info.uploaderUrl.orEmpty()
                    )
                )
            )
        } catch (e: Exception) {
            OnlineResult.Error("Could not load track link: ${e.message ?: "Error"}", e)
        }
    }

    /**
     * Fetches SoundCloud's native related streams (`StreamInfo.getRelatedItems()`)
     * for seamless radio-style autoplay and "Made For You" discovery.
     */
    suspend fun fetchSoundCloudRelatedTracks(
        trackPageUrl: String,
        excludeSeedTitle: String? = null,
        existingCoreKeys: Set<String> = emptySet(),
        limit: Int = 20
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        if (!isSoundCloudUrl(trackPageUrl)) {
            return@withContext OnlineResult.Success(emptyList())
        }
        ensureInitialized()
        try {
            val rawTracks = withSoundCloudClientRetry {
                val info = StreamInfo.getInfo(ServiceList.SoundCloud, trackPageUrl)
                val genreHint = info.category.orEmpty().ifBlank { info.tags.firstOrNull().orEmpty() }
                info.relatedItems.toOnlineTracks(OnlineService.SOUNDCLOUD, genreHint)
            }
            val seedCore = excludeSeedTitle?.takeIf { it.isNotBlank() }?.let { extractCoreTitle(it) }.orEmpty()
            val seenUrls = HashSet<String>().apply { add(trackPageUrl) }
            val seenCores = HashSet<String>(existingCoreKeys)
            val filtered = ArrayList<OnlineTrack>(limit)
            for (t in rawTracks) {
                if (!seenUrls.add(t.pageUrl)) continue
                val core = extractCoreTitle(t.title)
                if (seedCore.isNotBlank() && isSameOrVariantSong(seedCore, core)) continue
                if (seenCores.any { isSameOrVariantSong(it, core) }) continue
                if (core.isNotBlank()) seenCores.add(core)
                filtered.add(t)
                if (filtered.size >= limit) break
            }
            OnlineResult.Success(filtered)
        } catch (e: Exception) {
            Log.w(TAG, "Related items failed for $trackPageUrl: ${e.message}")
            OnlineResult.Error("Could not fetch related tracks.", e)
        }
    }

    /**
     * Searches the song on YouTube Music and returns YouTube Music's Up Next / Radio recommendations
     * (via InnerTube WEB_REMIX `/search` + `/next` with `RDAMVM{videoId}`), with automatic fallback
     * to NewPipeExtractor `ServiceList.YouTube` related items.
     * Each returned track carries `service = OnlineService.YOUTUBE_MUSIC` and resolves cleanly
     * to a playable SoundCloud audio stream when tapped.
     */
    suspend fun fetchYouTubeMusicRecommendations(
        title: String,
        artist: String = "",
        excludeSeedTitle: String? = null,
        limit: Int = 80
    ): OnlineResult<List<OnlineTrack>> {
        return when (val res = fetchYouTubeMusicRadioQueue(
            title = title,
            artist = artist,
            excludeSeedTitle = excludeSeedTitle,
            limit = limit
        )) {
            is OnlineResult.Success -> OnlineResult.Success(res.data.tracks)
            is OnlineResult.Disabled -> res
            is OnlineResult.Unavailable -> res
            is OnlineResult.RateLimited -> res
            is OnlineResult.Error -> res
        }
    }

    /**
     * Fetches the authentic YouTube Music Up Next / Radio queue (`RDAMVM{videoId}`) including
     * real filter chips (Familiar, Popular, Discover, Deep cuts, Party, etc.) and follows
     * continuation tokens to populate a full 50–100 song queue.
     * Skips the `/search` round-trip when [seedVideoId] is already known.
     */
    suspend fun fetchYouTubeMusicRadioQueue(
        title: String,
        artist: String = "",
        seedVideoId: String = "",
        filterParams: String = "",
        filterPlaylistId: String = "",
        excludeSeedTitle: String? = null,
        limit: Int = 80
    ): OnlineResult<YtMusicRadioResult> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val titleBeforePipe = title.substringBefore("|").trim().ifBlank { title.trim() }
        val cleanTitle = extractCoreTitle(titleBeforePipe).ifBlank { titleBeforePipe }
        val knownVid = seedVideoId.trim().takeIf { it.length >= 6 }.orEmpty()
        if (cleanTitle.isBlank() && knownVid.isBlank()) {
            return@withContext OnlineResult.Success(YtMusicRadioResult(emptyList()))
        }
        val cleanArtist = artist
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(unknown|various artists|official|vevo)\b""", RegexOption.IGNORE_CASE), "")
            .trim()
        val searchQuery = if (cleanArtist.isNotBlank() && !cleanTitle.lowercase().contains(cleanArtist.lowercase())) {
            "$cleanTitle $cleanArtist"
        } else {
            cleanTitle
        }

        // Primary: YouTube Music InnerTube WEB_REMIX `/next` with direct videoId + chip params + continuations
        val radioResult = runCatching {
            fetchYtMusicInnerTubeRadio(
                query = searchQuery,
                seedTitle = excludeSeedTitle ?: title,
                knownVideoId = knownVid,
                filterParams = filterParams,
                filterPlaylistId = filterPlaylistId,
                limit = limit
            )
        }.onFailure {
            Log.w(TAG, "YT Music InnerTube radio failed for '$searchQuery' (vid=$knownVid): ${it.message}")
        }.getOrNull()

        if (radioResult != null && radioResult.tracks.isNotEmpty()) {
            Log.i(
                TAG,
                "YT Music InnerTube returned ${radioResult.tracks.size} tracks and ${radioResult.chips.size} chips for vid=${radioResult.seedVideoId}"
            )
            return@withContext OnlineResult.Success(radioResult)
        }

        // If a third-party reupload videoId yielded no/sparse radio, resolve the canonical YT Music Song ID
        if (knownVid.isNotBlank() && searchQuery.isNotBlank() && filterParams.isBlank() && filterPlaylistId.isBlank()) {
            val canonicalRadio = runCatching {
                fetchYtMusicInnerTubeRadio(
                    query = searchQuery,
                    seedTitle = excludeSeedTitle ?: titleBeforePipe,
                    knownVideoId = "",
                    filterParams = "",
                    filterPlaylistId = "",
                    limit = limit
                )
            }.getOrNull()
            if (canonicalRadio != null && canonicalRadio.tracks.isNotEmpty()) {
                return@withContext OnlineResult.Success(canonicalRadio)
            }
        }

        // Fallback: NewPipeExtractor YouTube search -> StreamInfo.relatedItems
        val fallbackTracks = runCatching {
            ensureInitialized()
            val targetUrl = if (knownVid.isNotBlank()) {
                "https://music.youtube.com/watch?v=$knownVid"
            } else {
                val ytSearch = ServiceList.YouTube.getSearchExtractor(
                    searchQuery,
                    listOf(org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                    ""
                )
                ytSearch.fetchPage()
                val firstVideo = ytSearch.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .firstOrNull { !it.url.isNullOrBlank() && it.duration in 30L..900L }
                    ?: ytSearch.initialPage.items
                        .filterIsInstance<StreamInfoItem>()
                        .firstOrNull { !it.url.isNullOrBlank() }
                    ?: return@runCatching emptyList()
                firstVideo.url
            }

            val info = StreamInfo.getInfo(ServiceList.YouTube, targetUrl)
            val seedCore = extractCoreTitle(excludeSeedTitle ?: title)
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { !it.url.isNullOrBlank() && it.duration in 20L..900L }
                .map { item ->
                    val vidId = extractYouTubeVideoId(item.url)
                    OnlineTrack(
                        title = item.name.orEmpty(),
                        artist = item.uploaderName.orEmpty().replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), ""),
                        pageUrl = if (vidId.isNotBlank()) "https://music.youtube.com/watch?v=$vidId" else item.url,
                        durationSeconds = item.duration.coerceAtLeast(0L),
                        thumbnailUrl = item.thumbnails.lastOrNull()?.url.orEmpty(),
                        service = OnlineService.YOUTUBE_MUSIC,
                        viewCount = item.viewCount,
                        genre = "",
                        uploaderUrl = item.uploaderUrl.orEmpty()
                    )
                }
                .filterNot { seedCore.isNotBlank() && isSameOrVariantSong(seedCore, extractCoreTitle(it.title)) }
                .take(limit)
        }.onFailure {
            Log.w(TAG, "YouTube NewPipe fallback failed for '$searchQuery': ${it.message}")
        }.getOrDefault(emptyList())

        if (fallbackTracks.isNotEmpty()) {
            OnlineResult.Success(
                YtMusicRadioResult(
                    tracks = deduplicateTracks(fallbackTracks, excludeSeedTitle = excludeSeedTitle ?: title).take(limit),
                    chips = radioResult?.chips.orEmpty(),
                    seedVideoId = knownVid
                )
            )
        } else {
            OnlineResult.Unavailable("No YouTube Music recommendations found.")
        }
    }

    private fun fetchYtMusicInnerTubeRadio(
        query: String,
        seedTitle: String,
        knownVideoId: String = "",
        filterParams: String = "",
        filterPlaylistId: String = "",
        limit: Int
    ): YtMusicRadioResult? {
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val clientContext = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250101.01.00")
                .put("hl", "en")
                .put("gl", "US")
        )

        var videoId = knownVideoId.trim()
        if (videoId.length < 6 && query.isNotBlank()) {
            // Step 1: Search YouTube Music Songs for the seed song
            val searchPayload = JSONObject()
                .put("context", clientContext)
                .put("query", query)
                .put("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D")

            val searchReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                .post(searchPayload.toString().toRequestBody(jsonMedia))
                .build()

            val searchBody = probeClient.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (searchBody.isNotBlank()) {
                videoId = findFirstYtMusicVideoId(JSONObject(searchBody))
            }
            if (videoId.length < 6) {
                // Retry without strict Songs filter (remixes/edits/compilations)
                val broadPayload = JSONObject()
                    .put("context", clientContext)
                    .put("query", query)
                val broadReq = Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                    .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .post(broadPayload.toString().toRequestBody(jsonMedia))
                    .build()
                val broadBody = probeClient.newCall(broadReq).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                if (broadBody.isNotBlank()) {
                    videoId = findFirstYtMusicVideoId(JSONObject(broadBody))
                }
            }
        }
        if (videoId.length < 6) return null

        val targetPlaylistId = filterPlaylistId.trim().ifBlank { "RDAMVM$videoId" }
        val nextPayload = JSONObject()
            .put("context", clientContext)
            .put("videoId", videoId)
            .put("playlistId", targetPlaylistId)
            .put("isAudioOnly", true)
            .put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
        if (filterParams.isNotBlank()) {
            nextPayload.put("params", filterParams)
        }

        val nextReq = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/watch?v=$videoId")
            .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
            .post(nextPayload.toString().toRequestBody(jsonMedia))
            .build()

        val nextBody = probeClient.newCall(nextReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string().orEmpty()
        }
        if (nextBody.isBlank()) return null

        val nextRoot = JSONObject(nextBody)
        val raw = ArrayList<OnlineTrack>()
        collectPlaylistPanelTracks(nextRoot, raw)

        val chips = ArrayList<YtMusicRadioChip>()
        collectYtRadioChips(nextRoot, chips)

        // Follow up to 2 continuation tokens so we populate a full 50–100 song YT Music queue
        var continuationToken = findNextRadioContinuationToken(nextRoot)
        var pageCount = 0
        while (continuationToken.isNotBlank() && raw.size < limit && pageCount < 2) {
            pageCount++
            val contPayload = JSONObject()
                .put("context", clientContext)
                .put("continuation", continuationToken)
            val contReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/next?prettyPrint=false")
                .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/watch?v=$videoId")
                .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                .post(contPayload.toString().toRequestBody(jsonMedia))
                .build()
            val contBody = runCatching {
                probeClient.newCall(contReq).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
            }.getOrDefault("")
            if (contBody.isBlank()) break
            val contRoot = JSONObject(contBody)
            val beforeCount = raw.size
            collectPlaylistPanelTracks(contRoot, raw)
            if (raw.size == beforeCount) break
            continuationToken = findNextRadioContinuationToken(contRoot)
        }

        val seedCore = extractCoreTitle(seedTitle)
        val filtered = raw
            .filterNot { it.pageUrl.endsWith("v=$videoId") }
            .filterNot { seedCore.isNotBlank() && isSameOrVariantSong(seedCore, extractCoreTitle(it.title)) }
        val finalTracks = deduplicateTracks(filtered, excludeSeedTitle = seedTitle).take(limit)
        return YtMusicRadioResult(
            tracks = finalTracks,
            chips = chips.distinctBy { it.label.lowercase() }.take(12),
            seedVideoId = videoId
        )
    }

    private fun collectYtRadioChips(node: Any?, out: MutableList<YtMusicRadioChip>) {
        if (out.size >= 16) return
        when (node) {
            is JSONObject -> {
                val chip = node.optJSONObject("chipCloudChipRenderer")
                if (chip != null) {
                    val textObj = chip.optJSONObject("text")
                    val label = textObj?.optString("simpleText")?.takeIf { it.isNotBlank() }
                        ?: textObj?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                    val nav = chip.optJSONObject("navigationEndpoint")
                    val queueEndpoint = nav?.optJSONObject("queueUpdateCommand")
                        ?.optJSONObject("fetchContentsCommand")
                        ?.optJSONObject("watchEndpoint")
                        ?: nav?.optJSONObject("watchEndpoint")
                        ?: nav?.optJSONObject("watchPlaylistEndpoint")
                    val plId = queueEndpoint?.optString("playlistId").orEmpty().trim()
                    val vidId = queueEndpoint?.optString("videoId").orEmpty().trim()
                    val params = queueEndpoint?.optString("params").orEmpty().trim()
                    if (label.isNotBlank() && (params.isNotBlank() || plId.isNotBlank())) {
                        out.add(
                            YtMusicRadioChip(
                                label = label,
                                playlistId = plId,
                                videoId = vidId,
                                params = params
                            )
                        )
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectYtRadioChips(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectYtRadioChips(node.opt(i), out)
                }
            }
        }
    }

    private fun findNextRadioContinuationToken(node: Any?): String {
        when (node) {
            is JSONObject -> {
                val radioCont = node.optJSONObject("nextRadioContinuationData")
                    ?.optString("continuation").orEmpty().trim()
                if (radioCont.isNotBlank()) return radioCont
                val nextCont = node.optJSONObject("nextContinuationData")
                    ?.optString("continuation").orEmpty().trim()
                if (nextCont.isNotBlank()) return nextCont
                val cmdToken = node.optJSONObject("continuationCommand")
                    ?.optString("token").orEmpty().trim()
                if (cmdToken.isNotBlank()) return cmdToken
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findNextRadioContinuationToken(node.opt(keys.next()))
                    if (found.isNotEmpty()) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findNextRadioContinuationToken(node.opt(i))
                    if (found.isNotEmpty()) return found
                }
            }
        }
        return ""
    }

    private fun findFirstYtMusicVideoId(node: Any?): String {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    val direct = renderer.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
                    if (direct.length >= 6) return direct
                    val navId = renderer.optJSONObject("overlay")
                        ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("musicPlayButtonRenderer")
                        ?.optJSONObject("playNavigationEndpoint")
                        ?.optJSONObject("watchEndpoint")
                        ?.optString("videoId").orEmpty()
                    if (navId.length >= 6) return navId
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val found = findFirstYtMusicVideoId(node.opt(k))
                    if (found.isNotEmpty()) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findFirstYtMusicVideoId(node.opt(i))
                    if (found.isNotEmpty()) return found
                }
            }
        }
        return ""
    }

    /**
     * Fetches trending songs uploaded within the last ~2 months (<= 62 days) and arranges them
     * strictly in descending order of views (most watched / most viewed first).
     * Uses YouTube InnerTube WEB `/search` (`videoRenderer`, which exposes exact view counts and
     * upload timestamps) with NewPipeExtractor `ServiceList.YouTube` fallback, and maps every track
     * to `music.youtube.com/watch?v=$videoId` for SnapWC MP4 + Audio playback.
     */
    /**
     * Real-time YouTube Music song search using InnerTube `WEB` `/search` JSON endpoint
     * (with NewPipeExtractor YouTube fallback). Filters out non-music trailers/shorts/clips
     * and maps every result to `music.youtube.com/watch?v=<id>` (`OnlineService.YOUTUBE_MUSIC`).
     */
    suspend fun searchYouTubeMusic(
        query: String,
        limit: Int = 25
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext OnlineResult.Success(emptyList())

        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val remixContext = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250101.01.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        val collected = ArrayList<OnlineTrack>()

        fun queryYtMusic(params: String?) {
            val payload = JSONObject()
                .put("context", remixContext)
                .put("query", trimmed)
            if (!params.isNullOrBlank()) {
                payload.put("params", params)
            }
            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            val body = probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                resp.body?.string().orEmpty()
            }
            if (body.isNotBlank()) {
                collectYtMusicListItems(JSONObject(body), collected, maxItems = limit.coerceAtLeast(25))
            }
        }

        // Primary: genuine YouTube Music InnerTube WEB_REMIX `/search` filtered to Songs
        runCatching {
            queryYtMusic("EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D")
        }.onFailure {
            Log.w(TAG, "YT Music WEB_REMIX song search failed for '$trimmed': ${it.message}")
        }

        // Secondary: broad YouTube Music WEB_REMIX search (includes videos/remixes/edits when songs filter is sparse)
        if (collected.size < minOf(limit, 12)) {
            runCatching {
                queryYtMusic(null)
            }.onFailure {
                Log.w(TAG, "YT Music WEB_REMIX broad search failed for '$trimmed': ${it.message}")
            }
        }

        // Tertiary fallback: NewPipeExtractor's dedicated YouTube Music Songs search extractor
        if (collected.size < 5) {
            runCatching {
                ensureInitialized()
                val extractor = ServiceList.YouTube.getSearchExtractor(
                    trimmed,
                    listOf(org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                    ""
                )
                extractor.fetchPage()
                extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .forEach { item ->
                        val url = item.url ?: return@forEach
                        val vidId = extractYouTubeVideoId(url)
                        if (vidId.length < 6) return@forEach
                        val title = item.name.orEmpty().trim()
                        val artist = item.uploaderName.orEmpty()
                            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                            .trim()
                            .ifBlank { "YT Music" }
                        if (title.isBlank() || isNonMusicVideo(title, artist)) return@forEach
                        collected.add(
                            OnlineTrack(
                                title = title,
                                artist = artist,
                                pageUrl = "https://music.youtube.com/watch?v=$vidId",
                                durationSeconds = item.duration.coerceAtLeast(0L),
                                thumbnailUrl = item.thumbnails.lastOrNull()?.url.orEmpty(),
                                service = OnlineService.YOUTUBE_MUSIC,
                                viewCount = item.viewCount.coerceAtLeast(0L)
                            )
                        )
                    }
            }.onFailure {
                Log.w(TAG, "NewPipe YT Music Songs fallback failed for '$trimmed': ${it.message}")
            }
        }

        OnlineResult.Success(collected.distinctBy { extractYouTubeVideoId(it.pageUrl).ifBlank { it.pageUrl } }.take(limit))
    }

    /**
     * Lazily resolves a single song (e.g. a Chosic AS queue item) to its best matching
     * YouTube Music audio/video entry using InnerTube WEB_REMIX `/search` (with broad
     * WEB_REMIX and NewPipeExtractor YouTube fallbacks).
     * Returns the matched [OnlineTrack] with [OnlineTrack.resolvedVideoId] populated.
     */
    suspend fun resolveYouTubeMusicVideoMatch(
        title: String,
        artist: String = ""
    ): OnlineResult<OnlineTrack> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val query = ChosicSeedCleaner.buildSeedQuery(title, artist)
        if (query.isBlank()) {
            return@withContext OnlineResult.Unavailable("Missing title for YouTube Music lookup.")
        }

        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val clientContext = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250101.01.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        val candidates = ArrayList<OnlineTrack>()

        fun queryInnerTube(params: String?) {
            val payload = JSONObject()
                .put("context", clientContext)
                .put("query", query)
            if (!params.isNullOrBlank()) {
                payload.put("params", params)
            }
            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            val body = probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                resp.body?.string().orEmpty()
            }
            if (body.isNotBlank()) {
                collectYtMusicListItems(JSONObject(body), candidates, maxItems = 15)
            }
        }

        try {
            withTimeout(10_000L) {
                runCatching { queryInnerTube("EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D") }
                    .onFailure { Log.w(TAG, "YT Music lazy match (songs) failed for '$query': ${it.message}") }

                var bestSoFar = candidates
                    .filter { extractYouTubeVideoId(it.pageUrl).length >= 6 }
                    .maxByOrNull { ChosicSeedCleaner.scoreYouTubeCandidate(title, artist, it) }
                var bestScore = bestSoFar?.let { ChosicSeedCleaner.scoreYouTubeCandidate(title, artist, it) } ?: Int.MIN_VALUE

                if (bestSoFar == null || bestScore < 60) {
                    runCatching { queryInnerTube(null) }
                        .onFailure { Log.w(TAG, "YT Music lazy match (broad) failed for '$query': ${it.message}") }
                    bestSoFar = candidates
                        .filter { extractYouTubeVideoId(it.pageUrl).length >= 6 }
                        .maxByOrNull { ChosicSeedCleaner.scoreYouTubeCandidate(title, artist, it) }
                    bestScore = bestSoFar?.let { ChosicSeedCleaner.scoreYouTubeCandidate(title, artist, it) } ?: Int.MIN_VALUE
                }

                if (bestSoFar == null || bestScore < 35) {
                    runCatching {
                        ensureInitialized()
                        val extractor = ServiceList.YouTube.getSearchExtractor(query)
                        extractor.fetchPage()
                        extractor.initialPage.items
                            .filterIsInstance<StreamInfoItem>()
                            .take(10)
                            .forEach { item ->
                                val url = item.url ?: return@forEach
                                val vidId = extractYouTubeVideoId(url)
                                if (vidId.length < 6) return@forEach
                                val itemTitle = item.name.orEmpty().trim()
                                val itemArtist = item.uploaderName.orEmpty()
                                    .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                                    .trim()
                                    .ifBlank { "YT Music" }
                                if (itemTitle.isBlank() || isNonMusicVideo(itemTitle, itemArtist)) return@forEach
                                candidates.add(
                                    OnlineTrack(
                                        title = itemTitle,
                                        artist = itemArtist,
                                        pageUrl = "https://music.youtube.com/watch?v=$vidId",
                                        durationSeconds = item.duration.coerceAtLeast(0L),
                                        thumbnailUrl = item.thumbnails.lastOrNull()?.url.orEmpty(),
                                        service = OnlineService.YOUTUBE_MUSIC,
                                        viewCount = item.viewCount.coerceAtLeast(0L)
                                    )
                                )
                            }
                    }.onFailure {
                        Log.w(TAG, "NewPipe YT lazy match fallback failed for '$query': ${it.message}")
                    }
                }

                val winner = candidates
                    .distinctBy { extractYouTubeVideoId(it.pageUrl).ifBlank { it.pageUrl } }
                    .filter { extractYouTubeVideoId(it.pageUrl).length >= 6 }
                    .maxByOrNull { ChosicSeedCleaner.scoreYouTubeCandidate(title, artist, it) }
                    ?: return@withTimeout OnlineResult.Unavailable("No YouTube Music match found for '$title'.")

                val vidId = SnapWcMp4Extractor.extractYouTubeVideoId(winner.pageUrl)
                    ?: extractYouTubeVideoId(winner.pageUrl)
                OnlineResult.Success(
                    winner.copy(
                        pageUrl = "https://music.youtube.com/watch?v=$vidId",
                        service = OnlineService.YOUTUBE_MUSIC,
                        resolvedVideoId = vidId
                    )
                )
            }
        } catch (_: TimeoutCancellationException) {
            OnlineResult.Error("YouTube Music lookup timed out for '$title'.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: IOException) {
            OnlineResult.Error("Network error finding '$title' on YouTube Music.", e)
        } catch (e: Exception) {
            OnlineResult.Error("Could not match '$title' on YouTube Music.", e)
        }
    }

    /**
     * Resolves a [StarterSongOption] into up to [maxCandidates] ranked YouTube Music tracks
     * with [StarterSongOption.genre] attached. Supports `/browse/MPREb_...` album/single pages
     * as well as `search?q=...` links, and keeps unfiltered / long / livestream tracks (e.g. Lo-Fi)
     * so every onboarding preview box loads artwork and has backup playable videoIds.
     */
    suspend fun resolveStarterSongCandidates(
        song: StarterSongOption,
        maxCandidates: Int = 5
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val remixContext = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250101.01.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        val candidates = ArrayList<OnlineTrack>()
        var browseArtFallback = ""

        fun findBestThumbnail(node: Any?): String {
            when (node) {
                is JSONObject -> {
                    val thumbs = node.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                    if (thumbs != null && thumbs.length() > 0) {
                        val url = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                        if (url.isNotBlank()) return url
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val found = findBestThumbnail(node.opt(keys.next()))
                        if (found.isNotBlank()) return found
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val found = findBestThumbnail(node.opt(i))
                        if (found.isNotBlank()) return found
                    }
                }
            }
            return ""
        }

        fun postYtMusic(endpoint: String, payload: JSONObject): JSONObject? {
            return runCatching {
                val req = Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
                    .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                val body = probeClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    resp.body?.string().orEmpty()
                }
                if (body.isNotBlank()) JSONObject(body) else null
            }.onFailure {
                Log.w(TAG, "YT Music $endpoint failed for '${song.title}': ${it.message}")
            }.getOrNull()
        }

        fun queryRemixSearch(q: String, params: String?) {
            val payload = JSONObject()
                .put("context", remixContext)
                .put("query", q)
            if (!params.isNullOrBlank()) payload.put("params", params)
            val root = postYtMusic("search", payload) ?: return
            collectYtMusicListItems(root, candidates, maxItems = 25)
        }

        try {
            withTimeout(12_000L) {
                // 1. Direct YouTube Music /browse/<id> lookup when supplied (e.g. Blinding Lights)
                val browseId = song.browseId
                if (!browseId.isNullOrBlank()) {
                    val browseJson = postYtMusic(
                        endpoint = "browse",
                        payload = JSONObject()
                            .put("context", remixContext)
                            .put("browseId", browseId)
                    )
                    if (browseJson != null) {
                        browseArtFallback = findBestThumbnail(browseJson.optJSONObject("header") ?: browseJson)
                        val browseItems = ArrayList<OnlineTrack>()
                        collectYtMusicListItems(browseJson, browseItems, maxItems = 15)
                        browseItems.forEach { tr ->
                            candidates.add(
                                tr.copy(
                                    thumbnailUrl = tr.thumbnailUrl.ifBlank { browseArtFallback },
                                    genre = song.genre
                                )
                            )
                        }
                    }
                }

                // 2. YouTube Music WEB_REMIX song search (returns Topic/Audio uploads that embed reliably)
                val primaryQuery = song.searchQuery
                val urlQuery = song.urlSearchQuery
                if (candidates.size < maxCandidates) {
                    queryRemixSearch(primaryQuery, "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D")
                }
                // 3. Broad YouTube Music search (captures Lo-Fi / mixes / videos / edits)
                if (candidates.size < 3) {
                    queryRemixSearch(primaryQuery, null)
                }
                if (candidates.size < 3 && !urlQuery.isNullOrBlank() && !urlQuery.equals(primaryQuery, ignoreCase = true)) {
                    queryRemixSearch(urlQuery, null)
                }

                // 4. InnerTube WEB search without strict 45s-600s duration cutoff (handles livestreams/long mixes)
                if (candidates.size < 2) {
                    runCatching {
                        val webContext = JSONObject().put(
                            "client",
                            JSONObject()
                                .put("clientName", "WEB")
                                .put("clientVersion", "2.20250101.00.00")
                                .put("hl", "en")
                                .put("gl", "US")
                        )
                        val payload = JSONObject()
                            .put("context", webContext)
                            .put("query", primaryQuery)
                        val req = Request.Builder()
                            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                            .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                            .header("Origin", "https://www.youtube.com")
                            .header("Referer", "https://www.youtube.com/")
                            .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                            .post(payload.toString().toRequestBody(jsonMedia))
                            .build()
                        val body = probeClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use ""
                            resp.body?.string().orEmpty()
                        }
                        if (body.isNotBlank()) {
                            collectYouTubeVideoRenderers(JSONObject(body)) { track, _ ->
                                candidates.add(track)
                            }
                        }
                    }.onFailure {
                        Log.w(TAG, "WEB search fallback failed for '${song.title}': ${it.message}")
                    }
                }

                // 5. Final NewPipeExtractor fallback
                if (candidates.isEmpty()) {
                    runCatching {
                        ensureInitialized()
                        val extractor = ServiceList.YouTube.getSearchExtractor(primaryQuery)
                        extractor.fetchPage()
                        extractor.initialPage.items
                            .filterIsInstance<StreamInfoItem>()
                            .take(10)
                            .forEach { item ->
                                val url = item.url ?: return@forEach
                                val vidId = extractYouTubeVideoId(url)
                                if (vidId.length < 6) return@forEach
                                val itemTitle = item.name.orEmpty().trim()
                                val itemArtist = item.uploaderName.orEmpty()
                                    .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                                    .trim()
                                    .ifBlank { song.artist }
                                if (itemTitle.isBlank()) return@forEach
                                candidates.add(
                                    OnlineTrack(
                                        title = itemTitle,
                                        artist = itemArtist,
                                        pageUrl = "https://music.youtube.com/watch?v=$vidId",
                                        durationSeconds = item.duration.coerceAtLeast(0L),
                                        thumbnailUrl = item.thumbnails.lastOrNull()?.url.orEmpty(),
                                        service = OnlineService.YOUTUBE_MUSIC,
                                        viewCount = item.viewCount.coerceAtLeast(0L),
                                        genre = song.genre,
                                        resolvedVideoId = vidId
                                    )
                                )
                            }
                    }.onFailure {
                        Log.w(TAG, "NewPipe starter fallback failed for '${song.title}': ${it.message}")
                    }
                }

                val ranked = candidates
                    .mapNotNull { tr ->
                        val vidId = SnapWcMp4Extractor.extractYouTubeVideoId(tr.pageUrl)
                            ?: extractYouTubeVideoId(tr.pageUrl).takeIf { it.length == 11 }
                            ?: return@mapNotNull null
                        tr.copy(
                            pageUrl = "https://music.youtube.com/watch?v=$vidId",
                            thumbnailUrl = tr.thumbnailUrl.ifBlank { browseArtFallback },
                            service = OnlineService.YOUTUBE_MUSIC,
                            genre = song.genre,
                            resolvedVideoId = vidId
                        )
                    }
                    .distinctBy { it.resolvedVideoId }
                    .sortedByDescending { tr ->
                        var score = ChosicSeedCleaner.scoreYouTubeCandidate(song.title, song.artist, tr)
                        // Slight boost for album/audio uploads which embed more reliably than VEVO music videos
                        val artistLower = tr.artist.lowercase()
                        val titleLower = tr.title.lowercase()
                        if (titleLower.contains("official video") || titleLower.contains("music video")) score -= 8
                        if (titleLower.contains("audio") || titleLower.contains("lyric") || artistLower.contains("topic")) score += 10
                        score
                    }
                    .take(maxCandidates)

                if (ranked.isEmpty()) {
                    OnlineResult.Unavailable("No playable YouTube Music match found for '${song.title}'.")
                } else {
                    OnlineResult.Success(ranked)
                }
            }
        } catch (_: TimeoutCancellationException) {
            OnlineResult.Error("Lookup timed out for '${song.title}'.")
        } catch (e: IOException) {
            OnlineResult.Error("Network error finding '${song.title}'.", e)
        } catch (e: Exception) {
            OnlineResult.Error("Could not load '${song.title}'.", e)
        }
    }

    suspend fun fetchYouTubeMusicTrendingSongs(
        genreQuery: String = "",
        limit: Int = 35
    ): OnlineResult<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val remixContext = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250101.01.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        val cleanGenre = genreQuery.trim()
        val baseTopic = cleanGenre.replace(Regex("""\btrending songs\b""", RegexOption.IGNORE_CASE), "").trim()
        val ytmQueries = if (baseTopic.isNotBlank()) {
            listOf("$baseTopic songs", "$baseTopic hits")
        } else {
            listOf("top songs", "trending music")
        }
        val ytmResults = ArrayList<OnlineTrack>()
        for (q in ytmQueries) {
            runCatching {
                val payload = JSONObject()
                    .put("context", remixContext)
                    .put("query", q)
                    .put("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D")
                val req = Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                    .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                val body = probeClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    resp.body?.string().orEmpty()
                }
                if (body.isNotBlank()) {
                    collectYtMusicListItems(JSONObject(body), ytmResults, maxItems = limit.coerceAtLeast(35))
                }
            }.onFailure {
                Log.w(TAG, "YT Music trending WEB_REMIX failed for '$q': ${it.message}")
            }
        }
        val ytmCleaned = ytmResults
            .distinctBy { extractYouTubeVideoId(it.pageUrl).ifBlank { it.pageUrl } }
            .map { if (it.genre.isBlank() && cleanGenre.isNotBlank()) it.copy(genre = cleanGenre) else it }
            .take(limit)
        if (ytmCleaned.size >= 8) {
            return@withContext OnlineResult.Success(ytmCleaned)
        }

        // Fallback to dated WEB search only if YT Music returned too few songs
        val webContext = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20250101.00.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        val queries = if (baseTopic.isNotBlank()) {
            listOf("$baseTopic official audio", "$baseTopic song")
        } else {
            listOf("new hit song official audio", "trending songs")
        }
        val sortParamSets = listOf("CAMSBAgEEAE%3D", "CAMSBAgFEAE%3D")

        data class DatedTrack(val track: OnlineTrack, val ageDays: Int)
        val rawDated = ArrayList<DatedTrack>()
        for (t in ytmCleaned) {
            rawDated.add(DatedTrack(t, 1))
        }

        for (q in queries) {
            for (params in sortParamSets) {
                runCatching {
                    val payload = JSONObject()
                        .put("context", webContext)
                        .put("query", q)
                        .put("params", params)
                    val req = Request.Builder()
                        .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                        .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                        .header("Origin", "https://www.youtube.com")
                        .header("Referer", "https://www.youtube.com/")
                        .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                        .post(payload.toString().toRequestBody(jsonMedia))
                        .build()
                    val body = probeClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use ""
                        resp.body?.string().orEmpty()
                    }
                    if (body.isNotBlank()) {
                        collectYouTubeVideoRenderers(JSONObject(body)) { track, ageDays ->
                            rawDated.add(DatedTrack(track, ageDays))
                        }
                    }
                }.onFailure {
                    Log.w(TAG, "YT fallback trending search failed (q='$q', params='$params'): ${it.message}")
                }
            }
        }

        // Fallback via NewPipeExtractor YouTube search (provides viewCount + textualUploadDate)
        if (rawDated.size < 10) {
            for (q in queries) {
                runCatching {
                    ensureInitialized()
                    val extractor = ServiceList.YouTube.getSearchExtractor(q)
                    extractor.fetchPage()
                    extractor.initialPage.items
                        .filterIsInstance<StreamInfoItem>()
                        .forEach { item ->
                            val url = item.url ?: return@forEach
                            val vidId = extractYouTubeVideoId(url)
                            if (vidId.length < 6) return@forEach
                            if (item.duration !in 60L..480L) return@forEach
                            val title = item.name.orEmpty().trim()
                            val artist = item.uploaderName.orEmpty()
                                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                                .trim()
                                .ifBlank { "YouTube Music" }
                            if (title.isBlank() || isNonMusicVideo(title, artist)) return@forEach
                            val ageDays = parsePublishedAgeDays(item.textualUploadDate.orEmpty())
                                ?: return@forEach
                            val track = OnlineTrack(
                                title = title,
                                artist = artist,
                                pageUrl = "https://music.youtube.com/watch?v=$vidId",
                                durationSeconds = item.duration.coerceAtLeast(0L),
                                thumbnailUrl = item.thumbnails.lastOrNull()?.url.orEmpty(),
                                service = OnlineService.YOUTUBE_MUSIC,
                                viewCount = item.viewCount.coerceAtLeast(0L),
                                genre = cleanGenre
                            )
                            rawDated.add(DatedTrack(track, ageDays))
                        }
                }.onFailure {
                    Log.w(TAG, "NewPipe YT trending fallback failed for '$q': ${it.message}")
                }
            }
        }

        // Strictly filter to tracks uploaded within the last 2 months (<= 62 days),
        // deduplicate by video URL, and sort descending by viewCount (most watched first).
        val twoMonthMatches = rawDated
            .filter { it.ageDays in 0..62 && it.track.durationSeconds in 60L..540L }
            .distinctBy { it.track.pageUrl }
            .sortedByDescending { it.track.viewCount }
            .map { it.track }
            .take(limit)

        val finalList = if (twoMonthMatches.size >= 5) {
            twoMonthMatches
        } else {
            // Only widen slightly to 90 days if fewer than 5 strict 2-month hits exist for a niche genre
            rawDated
                .filter { it.ageDays in 0..90 && it.track.durationSeconds in 60L..540L }
                .distinctBy { it.track.pageUrl }
                .sortedByDescending { it.track.viewCount }
                .map { it.track }
                .take(limit)
                .ifEmpty {
                    rawDated
                        .filter { it.track.durationSeconds in 60L..540L }
                        .distinctBy { it.track.pageUrl }
                        .sortedByDescending { it.track.viewCount }
                        .map { it.track }
                        .take(limit)
                }
        }

        if (finalList.isNotEmpty()) {
            Log.i(TAG, "YT trending (<=2mo, sorted by views) returned ${finalList.size} songs (strict2mo=${twoMonthMatches.size}, filter='$cleanGenre')")
            OnlineResult.Success(finalList)
        } else {
            OnlineResult.Unavailable("No YouTube Music trending songs found from the last 2 months.")
        }
    }

    private fun collectYouTubeVideoRenderers(
        node: Any?,
        onTrack: (OnlineTrack, Int) -> Unit
    ) {
        when (node) {
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                if (vr != null) {
                    val videoId = vr.optString("videoId").trim()
                    val title = vr.optJSONObject("title")?.optJSONArray("runs")
                        ?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                    val publishedText = vr.optJSONObject("publishedTimeText")?.optString("simpleText").orEmpty()
                    val ageDays = parsePublishedAgeDays(publishedText)
                    val lenText = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
                    val durationSec = parseDurationSeconds(lenText)
                    val viewText = vr.optJSONObject("viewCountText")?.optString("simpleText")
                        ?.ifBlank {
                            vr.optJSONObject("shortViewCountText")?.optString("simpleText").orEmpty()
                        }
                        .orEmpty()
                    val views = parseViewCount(viewText)
                    val artist = vr.optJSONObject("ownerText")?.optJSONArray("runs")
                        ?.optJSONObject(0)?.optString("text")?.trim()
                        ?.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                        .orEmpty()
                        .ifBlank { "YouTube Music" }
                    val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                    } else ""
                    if (videoId.length >= 6 && title.isNotBlank() && ageDays != null && durationSec in 60L..480L) {
                        if (!isNonMusicVideo(title, artist) && hasMusicSignal(title, artist)) {
                            onTrack(
                                OnlineTrack(
                                    title = title,
                                    artist = artist,
                                    pageUrl = "https://music.youtube.com/watch?v=$videoId",
                                    durationSeconds = durationSec,
                                    thumbnailUrl = thumbUrl,
                                    service = OnlineService.YOUTUBE_MUSIC,
                                    viewCount = views,
                                    genre = ""
                                ),
                                ageDays
                            )
                        }
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    collectYouTubeVideoRenderers(node.opt(k), onTrack)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectYouTubeVideoRenderers(node.opt(i), onTrack)
                }
            }
        }
    }

    private val NON_MUSIC_REGEX = Regex(
        """\b(trailer|teaser|glimpse|promo|first\s*look|theatrical|official\s*trailer|movie\s*trailer|film\s*trailer|motion\s*poster|announcement|making\s*of|behind\s*the\s*scenes|bts\s*making|full\s*movie|movie\s*clip|movie\s*scene|deleted\s*scene|dialogue|sneak\s*peek|recap|episode|ep\.?\s*\d+|season\s*\d+|reaction|podcast|interview|breakdown|review|unboxing|gameplay|walkthrough|playthrough|tutorial|how\s*to|vlog|prank|comedy\s*scene|stand\s*up|news|debate|press\s*conference|highlights?|match\s*highlights|full\s*album|jukebox|nonstop\s*mix|shorts?|#shorts|ringtone|status\s*video|whatsapp\s*status|edit\s*pack)\b""",
        RegexOption.IGNORE_CASE
    )
    private val MUSIC_SIGNAL_REGEX = Regex(
        """\b(official\s*(music\s*)?video|music\s*video|official\s*audio|lyric(al|s)?(\s*video)?|song|audio|track|single|remix|acoustic|unplugged|live\s*session|feat\.?|ft\.?|mv|m/v|prod\.?|vevo|music|records|recordings|t-series|sony\s*music|zee\s*music|yrf|saregama|tips\s*official|universal\s*music|warner\s*music|atlantic|republic|interscope|def\s*jam|monstercat|spinnin|ultra\s*music|ncs|topic)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isNonMusicVideo(title: String, artist: String = ""): Boolean {
        val combined = "$title $artist"
        if (NON_MUSIC_REGEX.containsMatchIn(combined)) return true
        // Explicit check for movie/trailer channel suffixes
        val lowerArtist = artist.lowercase()
        if (lowerArtist.contains("pictures") && !lowerArtist.contains("music") && !lowerArtist.contains("records")) {
            return true
        }
        return false
    }

    private fun hasMusicSignal(title: String, artist: String): Boolean {
        return MUSIC_SIGNAL_REGEX.containsMatchIn(title) || MUSIC_SIGNAL_REGEX.containsMatchIn(artist)
    }

    private fun parsePublishedAgeDays(raw: String): Int? {
        val text = raw.lowercase().trim()
        if (text.isBlank()) return null
        if (text.contains("just now") || text.contains("streamed") && text.contains("minute")) return 0
        val match = Regex("""(\d+)\s+(second|minute|hour|day|week|month|year)s?""").find(text) ?: return null
        val n = match.groupValues[1].toIntOrNull() ?: return null
        return when (match.groupValues[2]) {
            "second", "minute", "hour" -> 0
            "day" -> n
            "week" -> n * 7
            "month" -> n * 30
            "year" -> n * 365
            else -> null
        }
    }

    private fun parseViewCount(raw: String): Long {
        val text = raw.lowercase().replace(",", "").replace("views", "").replace("view", "").trim()
        if (text.isBlank()) return 0L
        val match = Regex("""(\d+(?:\.\d+)?)\s*([kmb])?""").find(text) ?: return 0L
        val num = match.groupValues[1].toDoubleOrNull() ?: return 0L
        return when (match.groupValues[2]) {
            "b" -> (num * 1_000_000_000.0).toLong()
            "m" -> (num * 1_000_000.0).toLong()
            "k" -> (num * 1_000.0).toLong()
            else -> num.toLong()
        }
    }

    private fun collectYtMusicListItems(
        node: Any?,
        out: MutableList<OnlineTrack>,
        maxItems: Int = 70
    ) {
        if (out.size >= maxItems) return
        when (node) {
            is JSONObject -> {
                val item = node.optJSONObject("musicResponsiveListItemRenderer")
                if (item != null) {
                    parseYtMusicResponsiveItem(item)?.let { out.add(it) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    collectYtMusicListItems(node.opt(k), out, maxItems)
                    if (out.size >= maxItems) return
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectYtMusicListItems(node.opt(i), out, maxItems)
                    if (out.size >= maxItems) return
                }
            }
        }
    }

    private fun parseYtMusicResponsiveItem(renderer: JSONObject): OnlineTrack? {
        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
            .ifBlank {
                renderer.optJSONObject("overlay")
                    ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId").orEmpty()
            }
        if (videoId.length < 6) return null

        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val title = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim().orEmpty()
        if (title.isBlank()) return null

        val metaRuns = flexColumns.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        var artist = ""
        var durationSec = 0L
        if (metaRuns != null) {
            for (i in 0 until metaRuns.length()) {
                val txt = metaRuns.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (txt.isBlank() || txt == "•" || txt == "·" || txt == "," || txt == "&") continue
                if (txt.matches(Regex("""^\d{1,2}:\d{2}(:\d{2})?$"""))) {
                    durationSec = parseDurationSeconds(txt)
                    continue
                }
                val lower = txt.lowercase()
                if (lower == "song" || lower == "video" || lower == "single" || lower == "ep" || lower == "album") continue
                if (lower.contains("views") || lower.contains("plays")) continue
                if (artist.isBlank()) {
                    artist = txt
                }
            }
        }
        val thumbs = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
        } else ""

        return OnlineTrack(
            title = title,
            artist = artist.ifBlank { "YouTube Music" },
            pageUrl = "https://music.youtube.com/watch?v=$videoId",
            durationSeconds = durationSec,
            thumbnailUrl = thumbUrl,
            service = OnlineService.YOUTUBE_MUSIC,
            viewCount = -1L,
            genre = ""
        )
    }

    private fun collectPlaylistPanelTracks(node: Any?, out: MutableList<OnlineTrack>) {
        if (out.size >= 120) return
        when (node) {
            is JSONObject -> {
                val panel = node.optJSONObject("playlistPanelVideoRenderer")
                if (panel != null) {
                    val vidId = panel.optString("videoId").trim()
                    val title = panel.optJSONObject("title")?.optJSONArray("runs")
                        ?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                    if (vidId.length >= 6 && title.isNotBlank() && !isNonMusicVideo(title, "")) {
                        val artistRuns = panel.optJSONObject("longBylineText")?.optJSONArray("runs")
                            ?: panel.optJSONObject("shortBylineText")?.optJSONArray("runs")
                        val artist = artistRuns?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                            .ifBlank { "YouTube Music" }
                        if (!isNonMusicVideo(title, artist)) {
                            val lenText = panel.optJSONObject("lengthText")?.optJSONArray("runs")
                                ?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                            val thumbs = panel.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
                                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            } else ""
                            out.add(
                                OnlineTrack(
                                    title = title,
                                    artist = artist,
                                    pageUrl = "https://music.youtube.com/watch?v=$vidId",
                                    durationSeconds = parseDurationSeconds(lenText),
                                    thumbnailUrl = thumbUrl,
                                    service = OnlineService.YOUTUBE_MUSIC,
                                    viewCount = -1L,
                                    genre = ""
                                )
                            )
                        }
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    collectPlaylistPanelTracks(node.opt(k), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPlaylistPanelTracks(node.opt(i), out)
                }
            }
        }
    }

    private fun parseDurationSeconds(text: String): Long {
        if (text.isBlank()) return 0L
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
    }

    private fun extractYouTubeVideoId(url: String): String {
        val vMatch = Regex("""[?&]v=([A-Za-z0-9_-]{6,})""").find(url)
        if (vMatch != null) return vMatch.groupValues[1]
        val shortMatch = Regex("""youtu\.be/([A-Za-z0-9_-]{6,})""").find(url)
        return shortMatch?.groupValues?.get(1).orEmpty()
    }

    suspend fun resolveAudioStream(
        pageUrl: String,
        isFallback: Boolean = false,
        sourcePageUrl: String = "",
        audioQuality: com.example.playback.AudioQualityPreference = com.example.playback.AudioQualityPreference.DEFAULT
    ): OnlineResult<ResolvedAudioStream> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@withContext OnlineResult.Disabled()
        ensureInitialized()
        try {
            withTimeout(STREAM_RESOLVE_TIMEOUT_MS) {
                withSoundCloudClientRetry {
                    extractPlayableStreamInternal(pageUrl, isFallback, sourcePageUrl, audioQuality)
                }
            }
        } catch (_: TimeoutCancellationException) {
            Log.w(TAG, "Stream resolution timed out after ${STREAM_RESOLVE_TIMEOUT_MS}ms: $pageUrl")
            OnlineResult.Error("Stream lookup timed out after 12 seconds.")
        } catch (_: SoundCloudGoPlusContentException) {
            Log.w(TAG, "Restricted online track: $pageUrl")
            OnlineResult.Unavailable("This track requires a subscription on its source platform.")
        } catch (e: ReCaptchaException) {
            Log.w(TAG, "Rate-limited resolving stream: $pageUrl (${e.message ?: "HTTP 429"})")
            OnlineResult.RateLimited("Verification requested (HTTP 429). Try again later.")
        } catch (e: ContentNotAvailableException) {
            Log.w(TAG, "Stream unavailable: $pageUrl (${e.message ?: "unavailable"})")
            OnlineResult.Unavailable(e.message ?: "This track is unavailable.")
        } catch (e: ExtractionException) {
            Log.w(TAG, "Stream extraction failed: $pageUrl (${e.message ?: e::class.simpleName})")
            OnlineResult.Error("Extraction failed: ${e.message ?: e::class.simpleName}", e)
        } catch (e: IOException) {
            Log.w(TAG, "Network error resolving stream: $pageUrl (${e.message ?: "IO"})")
            OnlineResult.Error("Network error: ${e.message ?: "Check your internet connection."}", e)
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected stream error: $pageUrl (${e.message ?: e::class.simpleName})")
            OnlineResult.Error("Unexpected error: ${e.message ?: e::class.simpleName}", e)
        }
    }

    private fun extractPlayableStreamInternal(
        pageUrl: String,
        isFallback: Boolean,
        sourcePageUrl: String,
        audioQuality: com.example.playback.AudioQualityPreference = com.example.playback.AudioQualityPreference.DEFAULT
    ): OnlineResult<ResolvedAudioStream> {
        if (isYouTubeUrl(pageUrl)) {
            return extractYouTubeAudioStreamInternal(pageUrl, isFallback, sourcePageUrl, audioQuality)
        }
        val extractor = ServiceList.SoundCloud.getStreamExtractor(pageUrl)
        extractor.fetchPage()

        val candidates = orderAudioCandidates(extractor.audioStreams, audioQuality)
        if (candidates.isEmpty()) {
            return OnlineResult.Unavailable("No direct audio stream found for this track.")
        }

        var selected: AudioStream? = null
        var selectedUrl = ""
        var selectedIsHls = false
        var sawAuthFailure = false

        for (candidate in candidates) {
            val isHls = candidate.deliveryMethod == DeliveryMethod.HLS ||
                candidate.content.contains(".m3u8", ignoreCase = true) ||
                candidate.manifestUrl?.contains(".m3u8", ignoreCase = true) == true
            val candidateUrl = when {
                isHls && !candidate.manifestUrl.isNullOrBlank() -> candidate.manifestUrl!!
                else -> candidate.content
            }.trim()
            if (candidateUrl.isBlank()) continue
            if (!candidateUrl.startsWith("https://") && !candidateUrl.startsWith("http://")) continue

            val probeCode = probeStreamStatus(candidateUrl)
            if (probeCode == 401 || probeCode == 403) {
                sawAuthFailure = true
                Log.w(TAG, "SoundCloud candidate returned HTTP $probeCode (${candidate.format?.name})")
                continue
            }
            if (probeCode >= 400) {
                Log.w(TAG, "Skipping unreachable SoundCloud candidate HTTP $probeCode (${candidate.format?.name})")
                continue
            }

            selected = candidate
            selectedUrl = candidateUrl
            selectedIsHls = isHls
            break
        }

        if (selected == null && sawAuthFailure) {
            throw IOException("SoundCloud stream returned HTTP 401/403")
        }

        val bestAudio = selected ?: candidates.first().also {
            val isHls = it.deliveryMethod == DeliveryMethod.HLS ||
                it.content.contains(".m3u8", ignoreCase = true) ||
                it.manifestUrl?.contains(".m3u8", ignoreCase = true) == true
            selectedIsHls = isHls
            selectedUrl = if (isHls && !it.manifestUrl.isNullOrBlank()) it.manifestUrl!! else it.content
        }

        if (selectedUrl.isBlank()) {
            return OnlineResult.Unavailable("No playable audio URL available for this track.")
        }

        val resolvedMime = when {
            selectedIsHls -> "application/x-mpegURL"
            else -> bestAudio.format?.mimeType.orEmpty().ifBlank { "audio/mpeg" }
        }
        val formatLabel = buildString {
            append(bestAudio.format?.name ?: if (selectedIsHls) "HLS" else "AUDIO")
            if (selectedIsHls && !contains("HLS", ignoreCase = true)) append(" · HLS")
        }
        val rawCodec = bestAudio.codec.orEmpty().ifBlank { bestAudio.itagItem?.codec.orEmpty() }
        val sampleRate = bestAudio.itagItem?.sampleRate?.takeIf { it > 0 } ?: 0
        val channels = bestAudio.itagItem?.audioChannels?.takeIf { it > 0 } ?: 0
        val isLossless = com.example.playback.StreamQualitySelectionPolicy.isLosslessFormat(
            mimeType = resolvedMime,
            formatName = bestAudio.format?.name.orEmpty(),
            codec = rawCodec
        )
        val thumb = upscaleSoundCloudArtwork(extractor.thumbnails.firstOrNull()?.url.orEmpty())
        val genreHint = runCatching {
            extractor.category.orEmpty().ifBlank { extractor.tags.firstOrNull().orEmpty() }
        }.getOrDefault("")
        val viewCount = runCatching { extractor.viewCount }.getOrDefault(-1L)

        return OnlineResult.Success(
            ResolvedAudioStream(
                title = extractor.name.orEmpty(),
                artist = extractor.uploaderName.orEmpty(),
                durationSeconds = extractor.length.coerceAtLeast(0L),
                thumbnailUrl = thumb,
                streamUrl = selectedUrl,
                bitrateKbps = bestAudio.averageBitrate.coerceAtLeast(0),
                formatName = formatLabel,
                mimeType = resolvedMime,
                providerLabel = "YT Music",
                isFallback = isFallback,
                sourcePageUrl = sourcePageUrl.ifBlank { pageUrl },
                viewCount = viewCount,
                genre = genreHint,
                audioCodec = rawCodec,
                audioSampleRateHz = sampleRate,
                audioChannels = channels,
                audioIsLossless = isLossless,
                deliveryModeLabel = if (selectedIsHls) "Direct Audio (HLS)" else "Direct Audio",
                audioQualitySelected = audioQuality
            )
        )
    }

    private fun extractYouTubeAudioStreamInternal(
        pageUrl: String,
        isFallback: Boolean,
        sourcePageUrl: String,
        audioQuality: com.example.playback.AudioQualityPreference
    ): OnlineResult<ResolvedAudioStream> {
        val videoId = SavedSongIdPolicy.extractYouTubeId(pageUrl)
        val canonicalUrl = if (!videoId.isNullOrBlank()) {
            "https://www.youtube.com/watch?v=$videoId"
        } else {
            pageUrl.trim()
        }
        val extractor = ServiceList.YouTube.getStreamExtractor(canonicalUrl)
        extractor.fetchPage()

        val rawAudioStreams = extractor.audioStreams.orEmpty()
            .filter { s ->
                val url = s.content.orEmpty().trim()
                val isHls = s.deliveryMethod == DeliveryMethod.HLS ||
                    url.contains(".m3u8", ignoreCase = true) ||
                    s.manifestUrl?.contains(".m3u8", ignoreCase = true) == true
                url.startsWith("http", ignoreCase = true) && !isHls
            }
        if (rawAudioStreams.isEmpty()) {
            return OnlineResult.Unavailable("No downloadable YouTube audio stream found for this song.")
        }

        val candidates = rawAudioStreams.map { it.toQualityCandidate() }
        val pickedCandidate = com.example.playback.StreamQualitySelectionPolicy.selectBestAudio(
            candidates = candidates,
            preference = audioQuality,
            isMimeSupported = com.example.playback.AudioCodecCapabilities::isMimeSupported
        ) ?: candidates.maxByOrNull { it.bitrateKbps }
            ?: return OnlineResult.Unavailable("No compatible YouTube audio stream available.")

        val bestAudio = rawAudioStreams.firstOrNull { it.content == pickedCandidate.url }
            ?: rawAudioStreams.maxByOrNull { it.averageBitrate }
            ?: rawAudioStreams.first()
        val resolvedMime = bestAudio.format?.mimeType.orEmpty().ifBlank { "audio/mp4" }
        val rawCodec = bestAudio.codec.orEmpty().ifBlank { bestAudio.itagItem?.codec.orEmpty() }
        val thumb = extractor.thumbnails.orEmpty().lastOrNull()?.url.orEmpty()
            .ifBlank { if (!videoId.isNullOrBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else "" }
        val cleanArtist = extractor.uploaderName.orEmpty()
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val formatLabel = bestAudio.format?.name.orEmpty().ifBlank {
            if (resolvedMime.contains("webm", true)) "WEBM" else "M4A"
        }

        return OnlineResult.Success(
            ResolvedAudioStream(
                title = extractor.name.orEmpty(),
                artist = cleanArtist.ifBlank { "YT Music" },
                durationSeconds = extractor.length.coerceAtLeast(0L),
                thumbnailUrl = thumb,
                streamUrl = bestAudio.content,
                refererUrl = "",
                bitrateKbps = pickedCandidate.effectiveBitrateKbps.coerceAtLeast(bestAudio.averageBitrate.coerceAtLeast(0)),
                formatName = formatLabel,
                mimeType = resolvedMime,
                providerLabel = "YT Music",
                isFallback = isFallback,
                sourcePageUrl = sourcePageUrl.ifBlank { canonicalUrl },
                viewCount = runCatching { extractor.viewCount }.getOrDefault(-1L),
                genre = runCatching { extractor.category.orEmpty() }.getOrDefault(""),
                youtubeVideoId = videoId.orEmpty(),
                audioCodec = rawCodec,
                audioSampleRateHz = bestAudio.itagItem?.sampleRate?.takeIf { it > 0 } ?: 0,
                audioChannels = bestAudio.itagItem?.audioChannels?.takeIf { it > 0 } ?: 0,
                audioIsLossless = false,
                deliveryModeLabel = "Direct Audio",
                audioQualitySelected = audioQuality
            )
        )
    }

    /**
     * Converts a NewPipe [AudioStream] into a testable [com.example.playback.AudioStreamCandidate]
     * using only actual source-exposed metadata (never estimating bitrate/sample rate/channels).
     */
    private fun AudioStream.toQualityCandidate(): com.example.playback.AudioStreamCandidate {
        val isHls = deliveryMethod == DeliveryMethod.HLS ||
            content.orEmpty().contains(".m3u8", ignoreCase = true) ||
            manifestUrl?.contains(".m3u8", ignoreCase = true) == true
        val resolvedUrl = when {
            isHls && !manifestUrl.isNullOrBlank() -> manifestUrl!!
            else -> content.orEmpty()
        }.trim()
        val itag = itagItem
        val rawCodec = codec.orEmpty().ifBlank { itag?.codec.orEmpty() }
        val mime = format?.mimeType.orEmpty()
        val fmtName = format?.name.orEmpty()
        val avgKbps = averageBitrate.takeIf { it > 0 } ?: (itag?.averageBitrate?.takeIf { it > 0 } ?: 0)
        val rawBps = bitrate.takeIf { it > 0 } ?: (itag?.bitrate?.takeIf { it > 0 } ?: 0)
        val sampleRate = itag?.sampleRate?.takeIf { it > 0 } ?: 0
        val channels = itag?.audioChannels?.takeIf { it > 0 } ?: 0
        val isDrc = runCatching { itag?.isDrc == true }.getOrDefault(false)
        return com.example.playback.AudioStreamCandidate(
            url = resolvedUrl,
            mimeType = mime,
            formatName = fmtName,
            codec = rawCodec,
            bitrateKbps = avgKbps,
            bitrateBps = rawBps,
            sampleRateHz = sampleRate,
            channelCount = channels,
            isProgressive = deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP,
            isHls = isHls,
            isDrc = isDrc,
            itag = itag?.id ?: -1
        )
    }

    private fun org.schabi.newpipe.extractor.stream.VideoStream.toQualityCandidate(): com.example.playback.VideoStreamCandidate {
        val itag = itagItem
        val rawCodec = codec.orEmpty().ifBlank { itag?.codec.orEmpty() }
        val resolvedWidth = width.takeIf { it > 0 } ?: (itag?.width?.takeIf { it > 0 } ?: 0)
        val resolvedHeight = height.takeIf { it > 0 } ?: (itag?.height?.takeIf { it > 0 } ?: 0)
        val resolvedFps = fps.takeIf { it > 0 } ?: (itag?.fps?.takeIf { it > 0 } ?: 0)
        val resolvedBps = bitrate.takeIf { it > 0 } ?: (itag?.bitrate?.takeIf { it > 0 } ?: 0)
        return com.example.playback.VideoStreamCandidate(
            url = content.orEmpty().trim(),
            mimeType = format?.mimeType.orEmpty(),
            formatName = format?.name.orEmpty(),
            codec = rawCodec,
            width = resolvedWidth,
            height = resolvedHeight,
            fps = resolvedFps,
            bitrateBps = resolvedBps,
            isVideoOnly = isVideoOnly,
            itag = itag?.id ?: -1
        )
    }

    /**
     * Ranks available audio streams independently using [com.example.playback.StreamQualitySelectionPolicy]
     * and actual device decoder compatibility via [com.example.playback.AudioCodecCapabilities].
     */
    private fun orderAudioCandidates(
        streams: List<AudioStream>,
        audioQuality: com.example.playback.AudioQualityPreference = com.example.playback.AudioQualityPreference.DEFAULT
    ): List<AudioStream> {
        val usable = streams.filter {
            (it.isUrl && !it.content.isNullOrBlank()) || !it.manifestUrl.isNullOrBlank()
        }
        if (usable.isEmpty()) return emptyList()
        val pairs = usable.map { it to it.toQualityCandidate() }
        val rankedUrls = com.example.playback.StreamQualitySelectionPolicy.rankAudioCandidates(
            candidates = pairs.map { it.second },
            preference = audioQuality,
            isMimeSupported = com.example.playback.AudioCodecCapabilities::isMimeSupported
        )
        val byUrl = LinkedHashMap<String, MutableList<AudioStream>>()
        for ((stream, candidate) in pairs) {
            byUrl.getOrPut(candidate.url) { mutableListOf() }.add(stream)
        }
        val out = ArrayList<AudioStream>(rankedUrls.size)
        for (c in rankedUrls) {
            val bucket = byUrl[c.url]
            if (!bucket.isNullOrEmpty()) {
                out.add(bucket.removeAt(0))
            }
        }
        return out
    }

    private fun probeStreamStatus(url: String): Int {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                .header("Range", "bytes=0-1")
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp -> resp.code }
        } catch (_: Exception) {
            -1
        }
    }

    private val YT_RAW_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")

    /**
     * Resolves a YouTube video ID from an [OnlineTrack], preferring [OnlineTrack.resolvedVideoId],
     * then parsing [OnlineTrack.pageUrl]. Returns an empty string if the track is not a YouTube URL
     * and has no pre-resolved video ID.
     */
    internal fun resolveYouTubeVideoIdFromTrack(track: OnlineTrack): String {
        val preResolved = track.resolvedVideoId.trim()
        if (YT_RAW_ID_REGEX.matches(preResolved)) return preResolved
        val fromSnap = SnapWcMp4Extractor.extractYouTubeVideoId(track.pageUrl)
        if (!fromSnap.isNullOrBlank()) return fromSnap
        val fromUrl = extractYouTubeVideoId(track.pageUrl)
        return if (YT_RAW_ID_REGEX.matches(fromUrl)) fromUrl else ""
    }

    private data class DirectVideoExtraction(
        val stream: ResolvedAudioStream,
        val likelyStaticArtTrack: Boolean
    )

    private suspend fun resolveOfficialYouTubeVideoId(
        title: String,
        artist: String,
        expectedDurationSec: Long,
        currentVideoId: String,
        bypassCache: Boolean = false
    ): String {
        if (currentVideoId.isBlank() || title.isBlank()) return currentVideoId
        if (!bypassCache) {
            officialVideoIdCache[currentVideoId]?.let { return it }
        }
        val cleanQuery = ChosicSeedCleaner.buildSeedQuery(title, artist)
        if (cleanQuery.isBlank()) return currentVideoId

        val candidates = ArrayList<OnlineTrack>()
        var hadSuccessfulSearch = false

        try {
            withContext(Dispatchers.IO) {
                withTimeout(8_000L) {
                    // 1) InnerTube WEB_REMIX search filtered strictly to Videos
                    runCatching {
                        val jsonMedia = "application/json; charset=utf-8".toMediaType()
                        val clientContext = JSONObject().put(
                            "client",
                            JSONObject()
                                .put("clientName", "WEB_REMIX")
                                .put("clientVersion", "1.20250101.01.00")
                                .put("hl", "en")
                                .put("gl", "US")
                        )
                        val payload = JSONObject()
                            .put("context", clientContext)
                            .put("query", cleanQuery)
                            .put("params", "EgWKAQIQAWoKEAMQBBAJEAoQBQ%3D%3D")
                        val req = Request.Builder()
                            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                            .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                            .header("Origin", "https://music.youtube.com")
                            .header("Referer", "https://music.youtube.com/")
                            .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
                            .post(payload.toString().toRequestBody(jsonMedia))
                            .build()
                        val body = probeClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use ""
                            resp.body?.string().orEmpty()
                        }
                        if (body.isNotBlank()) {
                            hadSuccessfulSearch = true
                            collectYtMusicListItems(JSONObject(body), candidates, maxItems = 12)
                        }
                    }.onFailure {
                        Log.w(TAG, "YT Music Videos search failed for '$cleanQuery': ${it.message}")
                    }

                    // 2) Standard YouTube search for "<title> <artist> official video"
                    runCatching {
                        ensureInitialized()
                        val extractor = ServiceList.YouTube.getSearchExtractor("$cleanQuery official video")
                        extractor.fetchPage()
                        hadSuccessfulSearch = true
                        extractor.initialPage.items
                            .filterIsInstance<StreamInfoItem>()
                            .take(12)
                            .forEach { item ->
                                val url = item.url ?: return@forEach
                                val vidId = extractYouTubeVideoId(url)
                                if (!YT_RAW_ID_REGEX.matches(vidId)) return@forEach
                                val itemTitle = item.name.orEmpty().trim()
                                val itemArtist = item.uploaderName.orEmpty().trim()
                                if (itemTitle.isBlank()) return@forEach
                                candidates.add(
                                    OnlineTrack(
                                        title = itemTitle,
                                        artist = itemArtist.ifBlank { "YouTube" },
                                        pageUrl = "https://www.youtube.com/watch?v=$vidId",
                                        durationSeconds = item.duration.coerceAtLeast(0L),
                                        thumbnailUrl = item.thumbnails.lastOrNull()?.url.orEmpty(),
                                        service = OnlineService.YOUTUBE_MUSIC,
                                        viewCount = item.viewCount.coerceAtLeast(0L),
                                        resolvedVideoId = vidId
                                    )
                                )
                            }
                    }.onFailure {
                        Log.w(TAG, "YouTube official video search failed for '$cleanQuery': ${it.message}")
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Official video lookup timed out or failed for '$cleanQuery': ${t.message}")
        }

        if (candidates.isEmpty()) {
            // Avoid poisoning the cache when both searches failed due to a transient error/timeout.
            if (hadSuccessfulSearch) {
                officialVideoIdCache[currentVideoId] = currentVideoId
            }
            return currentVideoId
        }

        var bestCandidate: OnlineTrack? = null
        var bestVideoId = ""
        var bestScore = Int.MIN_VALUE
        for (cand in candidates) {
            val candId = resolveYouTubeVideoIdFromTrack(cand)
            if (!YT_RAW_ID_REGEX.matches(candId)) continue
            val score = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate(
                targetTitle = title,
                targetArtist = artist,
                candidate = cand,
                expectedDurationSec = expectedDurationSec,
                excludeVideoId = currentVideoId
            )
            if (score > bestScore) {
                bestScore = score
                bestCandidate = cand
                bestVideoId = candId
            }
        }

        val accepted = bestCandidate != null &&
            bestVideoId.isNotBlank() &&
            YouTubeOfficialVideoMatcher.isAcceptableOfficialVideoMatch(
                score = bestScore,
                targetTitle = title,
                candidateTitle = bestCandidate.title,
                candidateArtist = bestCandidate.artist
            )

        val resolved = if (accepted) {
            Log.i(TAG, "Official MV resolved for '$title' ($currentVideoId -> $bestVideoId, score=$bestScore): ${bestCandidate?.title}")
            bestVideoId
        } else {
            currentVideoId
        }
        if (hadSuccessfulSearch) {
            officialVideoIdCache[currentVideoId] = resolved
        }
        return resolved
    }

    private suspend fun extractDirectYouTubeVideoStream(
        videoId: String,
        effectiveTitle: String,
        effectiveArtist: String,
        effectiveDuration: Long,
        effectiveThumb: String,
        effectiveSourcePageUrl: String,
        effectiveViewCount: Long,
        effectiveGenre: String,
        wasBridgedFromNonYt: Boolean,
        videoQuality: com.example.playback.VideoQualityPreference,
        audioQuality: com.example.playback.AudioQualityPreference
    ): DirectVideoExtraction? {
        return try {
            withContext(Dispatchers.IO) {
                ensureInitialized()
                val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
                extractor.fetchPage()
                val uploader = extractor.uploaderName.orEmpty()
                val descriptionText = runCatching { extractor.description?.content.orEmpty() }.getOrDefault("")
                val extractorTitle = extractor.name.orEmpty()

                // 1) Preferred: independent adaptive video (up to user cap, default 720p HD)
                //    + highest-quality compatible audio (default Highest Available), merged via Media3.
                val videoOnlyCandidates = extractor.videoOnlyStreams
                    .filter { !it.content.isNullOrBlank() }
                    .map { it.toQualityCandidate() }
                val audioCandidates = extractor.audioStreams
                    .filter { !it.content.isNullOrBlank() }
                    .map { it.toQualityCandidate() }

                val bestVideoOnly = com.example.playback.StreamQualitySelectionPolicy.selectBestVideo(
                    candidates = videoOnlyCandidates,
                    preference = videoQuality,
                    isMimeSupported = com.example.playback.AudioCodecCapabilities::isMimeSupported
                )
                val bestAudioOnly = com.example.playback.StreamQualitySelectionPolicy.selectBestAudio(
                    candidates = audioCandidates,
                    preference = audioQuality,
                    isMimeSupported = com.example.playback.AudioCodecCapabilities::isMimeSupported
                )

                if (bestVideoOnly != null && bestAudioOnly != null) {
                    val vMime = bestVideoOnly.mimeType.ifBlank { "video/mp4" }
                    val aMime = bestAudioOnly.mimeType.ifBlank { "audio/webm" }
                    val aLabel = com.example.playback.StreamQualitySelectionPolicy.friendlyCodecName(aMime, bestAudioOnly.codec)
                        .ifBlank { bestAudioOnly.formatName.uppercase() }
                    val vLabel = if (bestVideoOnly.height > 0) "${bestVideoOnly.height}p" else bestVideoOnly.formatName.uppercase()
                    val isStaticArt = YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack(
                        uploaderName = uploader,
                        description = descriptionText,
                        title = extractorTitle,
                        bestVideoBitrateBps = bestVideoOnly.bitrateBps,
                        bestVideoHeight = bestVideoOnly.height
                    )
                    DirectVideoExtraction(
                        stream = ResolvedAudioStream(
                            title = effectiveTitle.ifBlank { extractorTitle },
                            artist = effectiveArtist.ifBlank { uploader },
                            durationSeconds = if (extractor.length > 0L) extractor.length else effectiveDuration,
                            thumbnailUrl = effectiveThumb.ifBlank { extractor.thumbnails.lastOrNull()?.url.orEmpty() },
                            streamUrl = bestVideoOnly.url,
                            separateAudioUrl = bestAudioOnly.url,
                            separateAudioMime = aMime,
                            bitrateKbps = bestAudioOnly.effectiveBitrateKbps,
                            formatName = listOf(vLabel, aLabel).filter { it.isNotBlank() }.joinToString(" + "),
                            mimeType = vMime,
                            providerLabel = "YouTube",
                            isFallback = wasBridgedFromNonYt,
                            sourcePageUrl = effectiveSourcePageUrl,
                            viewCount = effectiveViewCount,
                            genre = effectiveGenre,
                            hasVideo = true,
                            isYouTubeIframe = false,
                            youtubeVideoId = videoId,
                            audioCodec = bestAudioOnly.codec.ifBlank { aMime },
                            audioSampleRateHz = bestAudioOnly.sampleRateHz,
                            audioChannels = bestAudioOnly.channelCount,
                            audioIsLossless = bestAudioOnly.isLossless,
                            videoWidth = bestVideoOnly.width,
                            videoHeight = bestVideoOnly.height,
                            videoCodec = bestVideoOnly.codec.ifBlank { vMime },
                            videoFps = bestVideoOnly.fps,
                            deliveryModeLabel = "YT Video + Max Audio",
                            videoQualitySelected = videoQuality,
                            audioQualitySelected = audioQuality
                        ),
                        likelyStaticArtTrack = isStaticArt
                    )
                } else {
                    // 2) Fallback: best compatible muxed YouTube video stream up to user cap
                    val muxedCandidates = extractor.videoStreams
                        .filter { !it.isVideoOnly && !it.content.isNullOrBlank() }
                        .map { it.toQualityCandidate() }
                    val bestMuxed = com.example.playback.StreamQualitySelectionPolicy.selectBestVideo(
                        candidates = muxedCandidates,
                        preference = videoQuality,
                        isMimeSupported = com.example.playback.AudioCodecCapabilities::isMimeSupported
                    )
                    bestMuxed?.let { stream ->
                        val mime = stream.mimeType.ifBlank { "video/mp4" }
                        val isStaticArt = YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack(
                            uploaderName = uploader,
                            description = descriptionText,
                            title = extractorTitle,
                            bestVideoBitrateBps = stream.bitrateBps,
                            bestVideoHeight = stream.height
                        )
                        DirectVideoExtraction(
                            stream = ResolvedAudioStream(
                                title = effectiveTitle.ifBlank { extractorTitle },
                                artist = effectiveArtist.ifBlank { uploader },
                                durationSeconds = if (extractor.length > 0L) extractor.length else effectiveDuration,
                                thumbnailUrl = effectiveThumb.ifBlank { extractor.thumbnails.lastOrNull()?.url.orEmpty() },
                                streamUrl = stream.url,
                                bitrateKbps = 0, // Muxed container audio bitrate is read live from ExoPlayer once decoded
                                formatName = stream.formatName.uppercase().ifBlank { "MP4" },
                                mimeType = mime,
                                providerLabel = "YouTube",
                                isFallback = wasBridgedFromNonYt,
                                sourcePageUrl = effectiveSourcePageUrl,
                                viewCount = effectiveViewCount,
                                genre = effectiveGenre,
                                hasVideo = true,
                                isYouTubeIframe = false,
                                youtubeVideoId = videoId,
                                videoWidth = stream.width,
                                videoHeight = stream.height,
                                videoCodec = stream.codec.ifBlank { mime },
                                videoFps = stream.fps,
                                deliveryModeLabel = "YT Muxed Video",
                                videoQualitySelected = videoQuality,
                                audioQualitySelected = audioQuality
                            ),
                            likelyStaticArtTrack = isStaticArt
                        )
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Resolves a track honoring independent [videoQuality] (default 720p HD cap, max 1280×720)
     * and [audioQuality] (default Highest Available):
     * - Audio mode (`forceAudioFallback = true`): selects the best compatible audio-only stream
     *   via [com.example.playback.StreamQualitySelectionPolicy].
     * - Video mode (`forceAudioFallback = false`): resolves the matching Official YouTube Music
     *   Video (avoiding static YT Music Art Tracks) and prefers **separate adaptive streams**
     *   (`videoOnlyStreams` + highest-quality `audioStreams`) merged synchronously by Media3
     *   `MergingMediaSource` so video stays at 720p while audio stays at maximum compatible quality.
     *   Falls back to best compatible muxed video stream up to cap, then YouTube Music audio.
     */
    suspend fun resolveWithSoundCloudFallback(
        track: OnlineTrack,
        context: Context? = null,
        forceAudioFallback: Boolean = true,
        videoQuality: com.example.playback.VideoQualityPreference = com.example.playback.VideoQualityPreference.DEFAULT,
        audioQuality: com.example.playback.AudioQualityPreference = com.example.playback.AudioQualityPreference.DEFAULT
    ): OnlineResult<ResolvedAudioStream> {
        if (!NewPipeConfig.ONLINE_ENABLED) return OnlineResult.Disabled()
        var matchedTrack: OnlineTrack? = null
        var videoId = resolveYouTubeVideoIdFromTrack(track)
        if (videoId.isBlank() && track.title.isNotBlank()) {
            when (val match = resolveYouTubeMusicVideoMatch(title = track.title, artist = track.artist)) {
                is OnlineResult.Success -> {
                    val resolvedId = resolveYouTubeVideoIdFromTrack(match.data)
                    if (resolvedId.isNotBlank()) {
                        matchedTrack = match.data
                        videoId = resolvedId
                    }
                }
                is OnlineResult.Disabled -> return match
                is OnlineResult.RateLimited -> return match
                is OnlineResult.Error -> {
                    return OnlineResult.Unavailable(
                        "Could not find a matching YouTube Music stream for '${track.title}'."
                    )
                }
                is OnlineResult.Unavailable -> {
                    return OnlineResult.Unavailable(
                        "Could not find a matching YouTube Music stream for '${track.title}'."
                    )
                }
            }
        }
        if (videoId.isBlank()) {
            return OnlineResult.Unavailable("Only YouTube / YouTube Music tracks are supported.")
        }
        val wasBridgedFromNonYt = matchedTrack != null
        val effectiveTitle = track.title.ifBlank { matchedTrack?.title.orEmpty() }
        val effectiveArtist = track.artist.ifBlank { matchedTrack?.artist.orEmpty() }
        val effectiveDuration = if (track.durationSeconds > 0L) track.durationSeconds else matchedTrack?.durationSeconds ?: 0L
        val effectiveThumb = track.thumbnailUrl.ifBlank { matchedTrack?.thumbnailUrl.orEmpty() }
        val effectiveSourcePageUrl = track.pageUrl.ifBlank { matchedTrack?.pageUrl.orEmpty() }
        val effectiveViewCount = if (track.viewCount > 0L) track.viewCount else matchedTrack?.viewCount ?: 0L
        val effectiveGenre = track.genre.ifBlank { matchedTrack?.genre.orEmpty() }

        // Video mode (only when explicitly requested): resolve the matching Official YouTube Music Video
        // so YT Music "Songs" Art Tracks don't play back as a static album-cover frame.
        // If no playable video is found, fall through cleanly to YT Music audio mode below.
        var noVideoFoundFallback = false
        if (!forceAudioFallback) {
            val targetVideoId = if (
                effectiveTitle.isNotBlank() &&
                !YouTubeOfficialVideoMatcher.looksAlreadyOfficialVideo(effectiveTitle, effectiveArtist)
            ) {
                resolveOfficialYouTubeVideoId(
                    title = effectiveTitle,
                    artist = effectiveArtist,
                    expectedDurationSec = effectiveDuration,
                    currentVideoId = videoId
                )
            } else {
                videoId
            }

            val firstExtraction = extractDirectYouTubeVideoStream(
                videoId = targetVideoId,
                effectiveTitle = effectiveTitle,
                effectiveArtist = effectiveArtist,
                effectiveDuration = effectiveDuration,
                effectiveThumb = effectiveThumb,
                effectiveSourcePageUrl = effectiveSourcePageUrl,
                effectiveViewCount = effectiveViewCount,
                effectiveGenre = effectiveGenre,
                wasBridgedFromNonYt = wasBridgedFromNonYt,
                videoQuality = videoQuality,
                audioQuality = audioQuality
            )

            // Secondary safety net: if we extracted the original ID and it turned out to be a static
            // Art Track / `- Topic` upload / low-bitrate still frame, force one fresh MV lookup.
            if (firstExtraction != null &&
                targetVideoId == videoId &&
                firstExtraction.likelyStaticArtTrack &&
                effectiveTitle.isNotBlank()
            ) {
                val retryVideoId = resolveOfficialYouTubeVideoId(
                    title = effectiveTitle,
                    artist = effectiveArtist,
                    expectedDurationSec = effectiveDuration,
                    currentVideoId = videoId,
                    bypassCache = true
                )
                if (retryVideoId != videoId) {
                    val retryExtraction = extractDirectYouTubeVideoStream(
                        videoId = retryVideoId,
                        effectiveTitle = effectiveTitle,
                        effectiveArtist = effectiveArtist,
                        effectiveDuration = effectiveDuration,
                        effectiveThumb = effectiveThumb,
                        effectiveSourcePageUrl = effectiveSourcePageUrl,
                        effectiveViewCount = effectiveViewCount,
                        effectiveGenre = effectiveGenre,
                        wasBridgedFromNonYt = wasBridgedFromNonYt,
                        videoQuality = videoQuality,
                        audioQuality = audioQuality
                    )
                    if (retryExtraction != null) {
                        return OnlineResult.Success(retryExtraction.stream)
                    }
                }
            }

            if (firstExtraction != null) {
                return OnlineResult.Success(firstExtraction.stream)
            }

            // If the swapped official MV ID failed to extract playable video, fall back to the original ID.
            if (targetVideoId != videoId) {
                val originalExtraction = extractDirectYouTubeVideoStream(
                    videoId = videoId,
                    effectiveTitle = effectiveTitle,
                    effectiveArtist = effectiveArtist,
                    effectiveDuration = effectiveDuration,
                    effectiveThumb = effectiveThumb,
                    effectiveSourcePageUrl = effectiveSourcePageUrl,
                    effectiveViewCount = effectiveViewCount,
                    effectiveGenre = effectiveGenre,
                    wasBridgedFromNonYt = wasBridgedFromNonYt,
                    videoQuality = videoQuality,
                    audioQuality = audioQuality
                )
                if (originalExtraction != null) {
                    return OnlineResult.Success(originalExtraction.stream)
                }
            }
            noVideoFoundFallback = true
        }

        // Audio mode (default, sticky fallback, or when YouTube video was not found):
        // extract best compatible audio-only stream from YT Music first, then YouTube.
        val audioUrls = listOf(
            "https://music.youtube.com/watch?v=$videoId",
            "https://www.youtube.com/watch?v=$videoId"
        )
        var hitNetworkTimeout = false
        for (targetUrl in audioUrls) {
            if (hitNetworkTimeout) break
            val ytAudio = try {
                withContext(Dispatchers.IO) {
                    ensureInitialized()
                    val extractor = ServiceList.YouTube.getStreamExtractor(targetUrl)
                    extractor.fetchPage()
                    val audioCandidates = extractor.audioStreams
                        .filter { !it.content.isNullOrBlank() }
                        .map { it.toQualityCandidate() }
                    val best = com.example.playback.StreamQualitySelectionPolicy.selectBestAudio(
                        candidates = audioCandidates,
                        preference = audioQuality,
                        isMimeSupported = com.example.playback.AudioCodecCapabilities::isMimeSupported
                    )
                    best?.let { candidate ->
                        val mime = candidate.mimeType.ifBlank { "audio/mp4" }
                        val fmtName = com.example.playback.StreamQualitySelectionPolicy.friendlyCodecName(mime, candidate.codec)
                            .ifBlank { candidate.formatName.uppercase() }
                            .ifBlank { "AUDIO" }
                        ResolvedAudioStream(
                            title = effectiveTitle.ifBlank { extractor.name.orEmpty() },
                            artist = effectiveArtist.ifBlank { extractor.uploaderName.orEmpty() },
                            durationSeconds = if (extractor.length > 0L) extractor.length else effectiveDuration,
                            thumbnailUrl = effectiveThumb.ifBlank { extractor.thumbnails.lastOrNull()?.url.orEmpty() },
                            streamUrl = candidate.url,
                            bitrateKbps = candidate.effectiveBitrateKbps,
                            formatName = fmtName,
                            mimeType = mime,
                            providerLabel = "YT Music",
                            isFallback = wasBridgedFromNonYt || noVideoFoundFallback,
                            sourcePageUrl = effectiveSourcePageUrl,
                            viewCount = effectiveViewCount,
                            genre = effectiveGenre,
                            hasVideo = false,
                            isYouTubeIframe = false,
                            youtubeVideoId = videoId,
                            audioCodec = candidate.codec,
                            audioSampleRateHz = candidate.sampleRateHz,
                            audioChannels = candidate.channelCount,
                            audioIsLossless = candidate.isLossless,
                            deliveryModeLabel = if (noVideoFoundFallback) "YT Music Audio (no video found)" else "Direct Audio",
                            videoQualitySelected = videoQuality,
                            audioQualitySelected = audioQuality
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (t is java.net.SocketTimeoutException || t.cause is java.net.SocketTimeoutException) {
                    hitNetworkTimeout = true
                }
                null
            }
            if (ytAudio != null) {
                return OnlineResult.Success(ytAudio)
            }
        }

        // Absolute last resort: keep Audio mode (hasVideo = false) so player never unexpectedly switches to Video.
        return OnlineResult.Success(
            ResolvedAudioStream(
                title = effectiveTitle,
                artist = effectiveArtist,
                durationSeconds = effectiveDuration,
                thumbnailUrl = effectiveThumb,
                streamUrl = "yt-iframe://$videoId",
                bitrateKbps = 0,
                formatName = "",
                mimeType = "text/html",
                providerLabel = "YT Music",
                isFallback = true,
                sourcePageUrl = effectiveSourcePageUrl,
                viewCount = effectiveViewCount,
                genre = effectiveGenre,
                hasVideo = false,
                isYouTubeIframe = true,
                youtubeVideoId = videoId,
                deliveryModeLabel = if (noVideoFoundFallback) "YT Music Audio (no video found)" else "YT Music Audio",
                videoQualitySelected = videoQuality,
                audioQualitySelected = audioQuality
            )
        )
    }

    /**
     * Strips parentheticals, brackets, punctuation, and slowed/reverb/remix/edit descriptors
     * so slowed, ultra slowed, super slowed, sped up, and reverbed copies collapse to the same core title.
     */
    fun extractCoreTitle(rawTitle: String): String {
        val cleaned = rawTitle.lowercase()
            .replace(BRACKETED_SEGMENT_REGEX, " ")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(VARIANT_NOISE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return cleaned.ifBlank {
            rawTitle.lowercase()
                .replace(NON_ALNUM_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }
    }

    fun isSameOrVariantSong(coreA: String, coreB: String): Boolean {
        if (coreA.isBlank() || coreB.isBlank()) return false
        if (coreA == coreB) return true
        val tokensA = coreA.split(" ").filter { it.length >= 3 }.toSet()
        val tokensB = coreB.split(" ").filter { it.length >= 3 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false
        val minSize = minOf(tokensA.size, tokensB.size)
        val maxSize = maxOf(tokensA.size, tokensB.size)
        if (minSize == 1 && maxSize == 1) {
            return tokensA.first() == tokensB.first()
        }
        val intersection = tokensA.intersect(tokensB)
        if (minSize >= 2 && intersection.size >= minSize) {
            return true
        }
        val sharedFuzzy = tokensA.count { a ->
            tokensB.any { b ->
                a == b || (a.length >= 4 && b.length >= 4 && (a.startsWith(b) || b.startsWith(a)))
            }
        }
        val overlapRatio = sharedFuzzy.toFloat() / minSize.toFloat()
        val coverageRatio = sharedFuzzy.toFloat() / maxSize.toFloat()
        return (minSize >= 2 && overlapRatio >= 0.75f && coverageRatio >= 0.5f)
    }

    fun deduplicateTracks(tracks: List<OnlineTrack>, excludeSeedTitle: String? = null): List<OnlineTrack> {
        val result = ArrayList<OnlineTrack>(tracks.size)
        val seenUrls = HashSet<String>()
        val seenCores = ArrayList<String>()
        val seedCore = excludeSeedTitle?.takeIf { it.isNotBlank() }?.let { extractCoreTitle(it) }.orEmpty()
        for (track in tracks) {
            if (!seenUrls.add(track.pageUrl)) continue
            val core = extractCoreTitle(track.title)
            if (seedCore.isNotBlank() && isSameOrVariantSong(seedCore, core)) continue
            if (seenCores.any { isSameOrVariantSong(it, core) }) continue
            if (core.isNotBlank()) seenCores.add(core)
            result.add(track)
        }
        return result
    }

    private fun scoreCandidate(target: OnlineTrack, candidate: OnlineTrack): Int {
        var score = 0
        val targetTitle = normalizeText(target.title)
        val candTitle = normalizeText(candidate.title)
        val targetArtist = normalizeText(target.artist)
        val candArtist = normalizeText(candidate.artist)

        if (candTitle == targetTitle) score += 100
        else if (candTitle.contains(targetTitle) || targetTitle.contains(candTitle)) score += 60

        val targetWords = targetTitle.split(" ").filter { it.length > 2 }.toSet()
        val candWords = candTitle.split(" ").filter { it.length > 2 }.toSet()
        score += (targetWords.intersect(candWords).size * 12)

        if (targetArtist.isNotBlank() && (candArtist.contains(targetArtist) || candTitle.contains(targetArtist))) {
            score += 35
        }
        if (target.durationSeconds > 0L && candidate.durationSeconds > 0L) {
            val diff = abs(target.durationSeconds - candidate.durationSeconds)
            score += when {
                diff <= 3L -> 40
                diff <= 10L -> 25
                diff <= 25L -> 10
                diff >= 90L -> -30
                else -> 0
            }
        }
        return score
    }

    private fun normalizeText(input: String): String {
        return input.lowercase()
            .replace(PAREN_OR_BRACKET_REGEX, " ")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun List<InfoItem>.toOnlineTracks(
        service: OnlineService = OnlineService.SOUNDCLOUD,
        genreHint: String = ""
    ): List<OnlineTrack> {
        return filterIsInstance<StreamInfoItem>()
            .filter { !it.url.isNullOrBlank() }
            .map { item ->
                OnlineTrack(
                    title = item.name.orEmpty(),
                    artist = item.uploaderName.orEmpty(),
                    pageUrl = item.url,
                    durationSeconds = item.duration.coerceAtLeast(0L),
                    thumbnailUrl = upscaleSoundCloudArtwork(item.thumbnails.firstOrNull()?.url.orEmpty()),
                    service = service,
                    viewCount = item.viewCount,
                    genre = genreHint,
                    uploaderUrl = item.uploaderUrl.orEmpty()
                )
            }
    }

    suspend fun runSelfTest(
        sampleQuery: String = "lofi"
    ): Map<String, String> = withContext(Dispatchers.IO) {
        if (!NewPipeConfig.ONLINE_ENABLED) {
            return@withContext mapOf("Status" to "DISABLED (ONLINE_ENABLED = false)")
        }
        ensureInitialized()
        val chartsStatus = when (val c = getSoundCloudCharts(limit = 5)) {
            is OnlineResult.Success -> "OK (${c.data.size} chart tracks)"
            is OnlineResult.Error -> "ERROR: ${c.message}"
            is OnlineResult.Unavailable -> "UNAVAILABLE: ${c.message}"
            is OnlineResult.RateLimited -> "RATE LIMITED: ${c.message}"
            is OnlineResult.Disabled -> "DISABLED"
        }
        val streamStatus = when (val searchRes = search(sampleQuery)) {
            is OnlineResult.Success -> {
                val first = searchRes.data.firstOrNull()
                if (first == null) {
                    "SEARCH OK (0 results)"
                } else {
                    when (val streamRes = resolveAudioStream(first.pageUrl)) {
                        is OnlineResult.Success ->
                            "OK (${searchRes.data.size} results, ${streamRes.data.bitrateKbps} kbps ${streamRes.data.formatName})"
                        is OnlineResult.Unavailable -> "SEARCH OK / STREAM UNAVAILABLE: ${streamRes.message}"
                        is OnlineResult.RateLimited -> "SEARCH OK / RATE LIMITED: ${streamRes.message}"
                        is OnlineResult.Error -> "SEARCH OK / STREAM ERROR: ${streamRes.message}"
                        is OnlineResult.Disabled -> "DISABLED"
                    }
                }
            }
            is OnlineResult.Unavailable -> "UNAVAILABLE: ${searchRes.message}"
            is OnlineResult.RateLimited -> "RATE LIMITED: ${searchRes.message}"
            is OnlineResult.Error -> "ERROR: ${searchRes.message}"
            is OnlineResult.Disabled -> "DISABLED"
        }
        Log.i(TAG, "Self-test [SoundCloud Charts]: $chartsStatus | [SoundCloud Stream]: $streamStatus")
        mapOf(
            "SC Charts" to chartsStatus,
            "SC Stream" to streamStatus
        )
    }
}
