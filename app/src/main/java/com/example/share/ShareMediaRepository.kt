package com.example.share

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.GalaDatabase
import com.example.online.NewPipeService
import com.example.online.SavedSongIdPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

private const val TAG = "ShareMediaRepository"
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

class ShareMediaRepository(private val context: Context) {
    private val appContext = context.applicationContext
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val tempDir: File
        get() = File(appContext.cacheDir, "share_downloads").apply { if (!exists()) mkdirs() }

    suspend fun resolveMedia(rawUrl: String): Result<ResolvedShareMedia> = withContext(Dispatchers.IO) {
        val cleaned = ShareMediaLinkParser.extractFirstUrl(rawUrl) ?: rawUrl.trim()
        if (!cleaned.startsWith("http://", ignoreCase = true) && !cleaned.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Please share a valid HTTP/HTTPS link."))
        }
        val platform = ShareMediaLinkParser.detectPlatform(cleaned)
        try {
            val resolved = when (platform) {
                SharePlatform.YOUTUBE, SharePlatform.YOUTUBE_MUSIC -> resolveYouTube(cleaned, platform)
                SharePlatform.SOUNDCLOUD -> resolveSoundCloud(cleaned)
                SharePlatform.INSTAGRAM, SharePlatform.FACEBOOK, SharePlatform.WEB -> resolveWebOrSocial(cleaned, platform)
            }
            Result.success(resolved)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to resolve $platform URL: $cleaned", t)
            Result.failure(Exception(t.message ?: "Could not inspect this link right now."))
        }
    }

    private fun resolveYouTube(rawUrl: String, platform: SharePlatform): ResolvedShareMedia {
        NewPipeService.ensureInitialized()
        val canonicalUrl = ShareMediaLinkParser.normalizeYouTubeUrl(rawUrl)
        val extractor = ServiceList.YouTube.getStreamExtractor(canonicalUrl)
        extractor.fetchPage()

        val title = extractor.name.orEmpty().ifBlank { "YouTube Video" }
        val author = extractor.uploaderName.orEmpty()
        val durationSec = extractor.length.coerceAtLeast(0L)
        val videoId = SavedSongIdPolicy.extractYouTubeId(canonicalUrl).orEmpty()
        val thumbnails = extractor.thumbnails.orEmpty().filter { !it.url.isNullOrBlank() }
        val bestThumb = thumbnails.maxByOrNull { it.width * it.height }?.url
            ?: if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else ""

        // --- Music / Audio Options ---
        val rawAudioStreams = extractor.audioStreams.orEmpty().filter { !it.content.isNullOrBlank() }
        val musicOptions = buildYouTubeMusicOptions(title, rawAudioStreams, durationSec)

        // --- Video Options (highest quality audio + video paired for MediaMuxer!) ---
        val rawVideoOnly = extractor.videoOnlyStreams.orEmpty().filter { !it.content.isNullOrBlank() }
        val rawMuxed = extractor.videoStreams.orEmpty().filter { !it.isVideoOnly && !it.content.isNullOrBlank() }
        val videoOptions = buildYouTubeVideoOptions(title, rawVideoOnly, rawMuxed, rawAudioStreams, durationSec)

        // --- Image / Thumbnail Options ---
        val imageOptions = buildYouTubeImageOptions(title, videoId, thumbnails.map { Triple(it.url, it.width, it.height) })

        // --- Subtitles / CC Options ---
        val subtitleOptions = extractor.subtitlesDefault.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .distinctBy { "${it.languageTag}_${it.format?.suffix.orEmpty()}" }
            .take(15)
            .mapIndexed { idx, sub ->
                val ext = sub.format?.suffix?.lowercase(Locale.US)?.ifBlank { "vtt" } ?: "vtt"
                ShareSubtitleOption(
                    id = "sub_${idx}_${sub.languageTag}",
                    languageName = sub.displayLanguageName.orEmpty().ifBlank { sub.languageTag.ifBlank { "Captions" } },
                    languageCode = sub.languageTag.orEmpty(),
                    formatExtension = ext,
                    url = sub.content
                )
            }

        return ResolvedShareMedia(
            sourceUrl = canonicalUrl,
            platform = platform,
            title = title,
            author = author,
            thumbnailUrl = bestThumb,
            durationSeconds = durationSec,
            musicOptions = musicOptions,
            videoOptions = videoOptions,
            imageOptions = imageOptions,
            subtitleOptions = subtitleOptions
        )
    }

    private fun buildYouTubeMusicOptions(
        title: String,
        streams: List<AudioStream>,
        durationSec: Long
    ): List<ShareFormatOption> {
        if (streams.isEmpty()) return emptyList()
        val m4a = streams.filter { it.format?.mimeType.orEmpty().contains("mp4", true) || it.format?.suffix.equals("m4a", true) }
            .sortedBy { it.averageBitrate }
        val webm = streams.filter { it.format?.mimeType.orEmpty().contains("webm", true) || it.format?.suffix.equals("webm", true) }
            .sortedBy { it.averageBitrate }

        val picked = LinkedHashMap<String, ShareFormatOption>()
        fun addAudio(s: AudioStream, label: String, subtitle: String, badge: String?, recommended: Boolean = false) {
            val mime = s.format?.mimeType.orEmpty().ifBlank { "audio/mp4" }
            val ext = when {
                mime.contains("webm", true) || mime.contains("opus", true) -> "webm"
                mime.contains("mpeg", true) || mime.contains("mp3", true) -> "mp3"
                else -> "m4a"
            }
            val kbps = s.averageBitrate.coerceAtLeast(if (s.bitrate > 0) (s.bitrate / 1000) else 128)
            val estBytes = ShareMediaLinkParser.estimateSizeBytes((kbps * 1000L), durationSec)
            val key = "${ext}_${kbps}"
            if (key !in picked) {
                picked[key] = ShareFormatOption(
                    id = "aud_$key",
                    category = ShareFormatCategory.MUSIC,
                    title = label,
                    subtitle = subtitle,
                    badge = badge,
                    estimatedBytes = estBytes,
                    url = s.content,
                    mimeType = mime,
                    extension = ext,
                    bitrateKbps = kbps,
                    isRecommended = recommended
                )
            }
        }

        // Fast M4A (~128K)
        m4a.minByOrNull { kotlin.math.abs(it.averageBitrate - 128) }?.let {
            val kbps = it.averageBitrate.coerceAtLeast(128)
            addAudio(it, "Fast (${kbps}K)", "M4A (${kbps}K), best for mobile play", "Fast")
        }
        // Lowest data saver
        val allSorted = streams.sortedBy { it.averageBitrate }
        allSorted.firstOrNull()?.let {
            val kbps = it.averageBitrate.coerceAtLeast(48)
            val extLabel = if (it.format?.mimeType.orEmpty().contains("webm", true)) "Opus" else "M4A"
            addAudio(it, "Saver $extLabel (${kbps}K)", "Smallest download size for quick listening", "Low")
        }
        // Mid WebM/Opus (~128-160K)
        webm.filter { it.averageBitrate in 90..180 }.maxByOrNull { it.averageBitrate }?.let {
            val kbps = it.averageBitrate.coerceAtLeast(128)
            addAudio(it, "Balanced Opus (${kbps}K)", "Crisp audio with efficient file size", null)
        }
        // Best available audio (prefer highest bitrate M4A for wide compatibility, or highest overall)
        val bestOverall = streams.maxByOrNull { it.averageBitrate }
        val bestM4a = m4a.maxByOrNull { it.averageBitrate }
        bestM4a?.let {
            val kbps = it.averageBitrate.coerceAtLeast(128)
            addAudio(it, "High Quality M4A (${kbps}K)", "Works on phones, Bluetooth speakers & car stereos", "HQ", recommended = true)
        }
        bestOverall?.let {
            if (it !== bestM4a) {
                val kbps = it.averageBitrate.coerceAtLeast(160)
                val extLabel = if (it.format?.mimeType.orEmpty().contains("webm", true)) "Opus" else "M4A"
                addAudio(it, "Max Audio $extLabel (${kbps}K)", "Highest raw audio bitrate from source", "Best", recommended = bestM4a == null)
            }
        }
        return picked.values.sortedBy { it.bitrateKbps }
    }

    private fun buildYouTubeVideoOptions(
        title: String,
        videoOnly: List<VideoStream>,
        muxed: List<VideoStream>,
        audioStreams: List<AudioStream>,
        durationSec: Long
    ): List<ShareFormatOption> {
        val bestM4aAudio = audioStreams
            .filter {
                val m = it.format?.mimeType.orEmpty().lowercase(Locale.US)
                "mp4" in m || "m4a" in m || it.format?.suffix.equals("m4a", true)
            }
            .maxByOrNull { it.averageBitrate }
        val bestWebmAudio = audioStreams
            .filter {
                val m = it.format?.mimeType.orEmpty().lowercase(Locale.US)
                "webm" in m || "opus" in m || it.format?.suffix.equals("webm", true)
            }
            .maxByOrNull { it.averageBitrate }
        val bestAnyAudio = bestM4aAudio ?: bestWebmAudio ?: audioStreams.maxByOrNull { it.averageBitrate }

        // Group best video stream per resolution height (prefer MP4/AVC for universal MediaMuxer compatibility, then WebM)
        val byHeight = LinkedHashMap<Int, ShareFormatOption>()
        val targetHeights = listOf(144, 240, 360, 480, 720, 1080, 1440, 2160)

        val candidatesByHeight = (videoOnly + muxed)
            .filter { it.height > 0 }
            .groupBy { it.height }

        val maxAvailableHeight = candidatesByHeight.keys.maxOrNull() ?: 0

        for ((height, list) in candidatesByHeight.toSortedMap()) {
            val mp4Only = list.filter {
                it.isVideoOnly && (it.format?.mimeType.orEmpty().contains("mp4", true) || it.format?.suffix.equals("mp4", true))
            }.maxByOrNull { it.bitrate }
            val webmOnly = list.filter {
                it.isVideoOnly && (it.format?.mimeType.orEmpty().contains("webm", true) || it.format?.suffix.equals("webm", true))
            }.maxByOrNull { it.bitrate }
            val progressive = list.filter { !it.isVideoOnly }.maxByOrNull { it.bitrate }

            // Prefer MP4 video-only + highest M4A audio (lossless MP4 MediaMuxer merge on all Android APIs!)
            val chosenOption = when {
                mp4Only != null && bestM4aAudio != null -> {
                    val vBitrate = if (mp4Only.bitrate > 0) mp4Only.bitrate.toLong() else defaultVideoBitrateBps(height)
                    val aBitrate = (bestM4aAudio.averageBitrate.coerceAtLeast(128)) * 1000L
                    val est = ShareMediaLinkParser.estimateSizeBytes(vBitrate + aBitrate, durationSec)
                    val (label, desc, badge) = describeVideoHeight(height, isMax = height == maxAvailableHeight, hasMux = true)
                    ShareFormatOption(
                        id = "vid_av_mp4_${height}",
                        category = ShareFormatCategory.VIDEO,
                        title = label,
                        subtitle = desc,
                        badge = badge,
                        estimatedBytes = est,
                        url = mp4Only.content,
                        mimeType = "video/mp4",
                        extension = "mp4",
                        separateAudioUrl = bestM4aAudio.content,
                        separateAudioMime = bestM4aAudio.format?.mimeType.orEmpty().ifBlank { "audio/mp4" },
                        heightPx = height,
                        widthPx = mp4Only.width,
                        bitrateKbps = ((vBitrate + aBitrate) / 1000L).toInt(),
                        isRecommended = height == maxAvailableHeight
                    )
                }
                progressive != null && height <= 720 -> {
                    val vBitrate = if (progressive.bitrate > 0) progressive.bitrate.toLong() else defaultVideoBitrateBps(height)
                    val est = ShareMediaLinkParser.estimateSizeBytes(vBitrate, durationSec)
                    val (label, desc, badge) = describeVideoHeight(height, isMax = height == maxAvailableHeight, hasMux = false)
                    ShareFormatOption(
                        id = "vid_mux_${height}",
                        category = ShareFormatCategory.VIDEO,
                        title = label,
                        subtitle = desc,
                        badge = badge,
                        estimatedBytes = est,
                        url = progressive.content,
                        mimeType = progressive.format?.mimeType.orEmpty().ifBlank { "video/mp4" },
                        extension = progressive.format?.suffix?.lowercase(Locale.US)?.ifBlank { "mp4" } ?: "mp4",
                        heightPx = height,
                        widthPx = progressive.width,
                        bitrateKbps = (vBitrate / 1000L).toInt(),
                        isRecommended = height == maxAvailableHeight
                    )
                }
                webmOnly != null && bestWebmAudio != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    val vBitrate = if (webmOnly.bitrate > 0) webmOnly.bitrate.toLong() else defaultVideoBitrateBps(height)
                    val aBitrate = (bestWebmAudio.averageBitrate.coerceAtLeast(128)) * 1000L
                    val est = ShareMediaLinkParser.estimateSizeBytes(vBitrate + aBitrate, durationSec)
                    val (label, desc, badge) = describeVideoHeight(height, isMax = height == maxAvailableHeight, hasMux = true)
                    ShareFormatOption(
                        id = "vid_av_webm_${height}",
                        category = ShareFormatCategory.VIDEO,
                        title = label,
                        subtitle = "$desc · WebM",
                        badge = badge,
                        estimatedBytes = est,
                        url = webmOnly.content,
                        mimeType = "video/webm",
                        extension = "webm",
                        separateAudioUrl = bestWebmAudio.content,
                        separateAudioMime = bestWebmAudio.format?.mimeType.orEmpty().ifBlank { "audio/webm" },
                        heightPx = height,
                        widthPx = webmOnly.width,
                        bitrateKbps = ((vBitrate + aBitrate) / 1000L).toInt(),
                        isRecommended = height == maxAvailableHeight
                    )
                }
                progressive != null -> {
                    val vBitrate = if (progressive.bitrate > 0) progressive.bitrate.toLong() else defaultVideoBitrateBps(height)
                    val est = ShareMediaLinkParser.estimateSizeBytes(vBitrate, durationSec)
                    val (label, desc, badge) = describeVideoHeight(height, isMax = height == maxAvailableHeight, hasMux = false)
                    ShareFormatOption(
                        id = "vid_mux_${height}",
                        category = ShareFormatCategory.VIDEO,
                        title = label,
                        subtitle = desc,
                        badge = badge,
                        estimatedBytes = est,
                        url = progressive.content,
                        mimeType = progressive.format?.mimeType.orEmpty().ifBlank { "video/mp4" },
                        extension = "mp4",
                        heightPx = height,
                        widthPx = progressive.width,
                        bitrateKbps = (vBitrate / 1000L).toInt(),
                        isRecommended = height == maxAvailableHeight
                    )
                }
                mp4Only != null && bestAnyAudio != null -> {
                    val vBitrate = if (mp4Only.bitrate > 0) mp4Only.bitrate.toLong() else defaultVideoBitrateBps(height)
                    val aBitrate = (bestAnyAudio.averageBitrate.coerceAtLeast(128)) * 1000L
                    val est = ShareMediaLinkParser.estimateSizeBytes(vBitrate + aBitrate, durationSec)
                    val (label, desc, badge) = describeVideoHeight(height, isMax = height == maxAvailableHeight, hasMux = true)
                    ShareFormatOption(
                        id = "vid_av_fallback_${height}",
                        category = ShareFormatCategory.VIDEO,
                        title = label,
                        subtitle = desc,
                        badge = badge,
                        estimatedBytes = est,
                        url = mp4Only.content,
                        mimeType = "video/mp4",
                        extension = "mp4",
                        separateAudioUrl = bestAnyAudio.content,
                        separateAudioMime = bestAnyAudio.format?.mimeType.orEmpty().ifBlank { "audio/mp4" },
                        heightPx = height,
                        widthPx = mp4Only.width,
                        bitrateKbps = ((vBitrate + aBitrate) / 1000L).toInt(),
                        isRecommended = height == maxAvailableHeight
                    )
                }
                else -> null
            }

            if (chosenOption != null && (height in targetHeights || height == maxAvailableHeight)) {
                byHeight[height] = chosenOption
            }
        }

        // If targetHeights filtering skipped an odd resolution (e.g. 540p, 1088p), fall back cleanly
        val sorted = byHeight.values.sortedBy { it.heightPx }
        return if (sorted.isNotEmpty()) sorted else {
            muxed.maxByOrNull { it.height }?.let { s ->
                val est = ShareMediaLinkParser.estimateSizeBytes(defaultVideoBitrateBps(s.height), durationSec)
                listOf(
                    ShareFormatOption(
                        id = "vid_best",
                        category = ShareFormatCategory.VIDEO,
                        title = "High quality (${s.height.takeIf { it > 0 } ?: 720}p)",
                        subtitle = "Direct video with audio",
                        badge = "Best",
                        estimatedBytes = est,
                        url = s.content,
                        mimeType = "video/mp4",
                        extension = "mp4",
                        heightPx = s.height,
                        isRecommended = true
                    )
                )
            }.orEmpty()
        }
    }

    private fun describeVideoHeight(height: Int, isMax: Boolean, hasMux: Boolean): Triple<String, String, String?> {
        val muxNote = if (hasMux) " · Best A+V" else ""
        return when {
            height >= 2160 -> Triple("Ultra HD (4K)", "Maximum clarity with highest audio$muxNote", if (isMax) "Best" else "4K")
            height >= 1440 -> Triple("High quality (${height}p)", "Ultra sharp 2K detail$muxNote", if (isMax) "Best" else "2K")
            height >= 1080 -> Triple("High quality (1080p)", "High details for full screen play$muxNote", if (isMax) "Best" else "HD")
            height >= 720 -> Triple("High quality (720p)", "Clear view and quick play$muxNote", if (isMax) "Best" else "HD")
            height >= 480 -> Triple("Fast (480p)", "Normal quality for quick play$muxNote", null)
            height >= 360 -> Triple("Fast (360p)", "Normal quality for quick play$muxNote", null)
            height >= 240 -> Triple("Fast (240p)", "Low quality for quick play$muxNote", null)
            else -> Triple("Fast (${height}p)", "Poor video quality, saves data", "Low")
        }
    }

    private fun defaultVideoBitrateBps(height: Int): Long = when {
        height >= 2160 -> 14_000_000L
        height >= 1440 -> 6_500_000L
        height >= 1080 -> 3_200_000L
        height >= 720 -> 1_600_000L
        height >= 480 -> 850_000L
        height >= 360 -> 500_000L
        height >= 240 -> 280_000L
        else -> 140_000L
    }

    private fun buildYouTubeImageOptions(
        title: String,
        videoId: String,
        thumbnails: List<Triple<String, Int, Int>>
    ): List<ShareFormatOption> {
        val out = LinkedHashMap<String, ShareFormatOption>()
        if (videoId.isNotBlank()) {
            val maxResUrl = "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"
            out["img_max"] = ShareFormatOption(
                id = "img_max",
                category = ShareFormatCategory.IMAGE,
                title = "Original Thumbnail (HD)",
                subtitle = "1280×720 JPG · Highest cover quality",
                badge = "HD",
                estimatedBytes = 180_000L,
                url = maxResUrl,
                mimeType = "image/jpeg",
                extension = "jpg",
                widthPx = 1280,
                heightPx = 720
            )
            val hqUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            out["img_hq"] = ShareFormatOption(
                id = "img_hq",
                category = ShareFormatCategory.IMAGE,
                title = "Standard Thumbnail",
                subtitle = "480×360 JPG · Fast download",
                badge = null,
                estimatedBytes = 42_000L,
                url = hqUrl,
                mimeType = "image/jpeg",
                extension = "jpg",
                widthPx = 480,
                heightPx = 360
            )
        } else {
            thumbnails.maxByOrNull { it.second * it.third }?.let { (url, w, h) ->
                out["img_best"] = ShareFormatOption(
                    id = "img_best",
                    category = ShareFormatCategory.IMAGE,
                    title = "Cover Image",
                    subtitle = if (w > 0 && h > 0) "${w}×${h} Image" else "Original cover image",
                    badge = "HD",
                    url = url,
                    mimeType = if (url.contains(".webp", true)) "image/webp" else "image/jpeg",
                    extension = if (url.contains(".webp", true)) "webp" else "jpg",
                    widthPx = w,
                    heightPx = h
                )
            }
        }
        return out.values.toList()
    }

    private fun resolveSoundCloud(url: String): ResolvedShareMedia {
        NewPipeService.ensureInitialized()
        val extractor = ServiceList.SoundCloud.getStreamExtractor(url)
        extractor.fetchPage()
        val title = extractor.name.orEmpty().ifBlank { "SoundCloud Track" }
        val author = extractor.uploaderName.orEmpty()
        val durationSec = extractor.length.coerceAtLeast(0L)
        val thumb = NewPipeService.upscaleSoundCloudArtwork(extractor.thumbnails.lastOrNull()?.url.orEmpty())

        val musicOptions = extractor.audioStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .sortedBy { it.averageBitrate }
            .mapIndexed { idx, s ->
                val mime = s.format?.mimeType.orEmpty().ifBlank { "audio/mpeg" }
                val ext = when {
                    mime.contains("opus", true) || mime.contains("ogg", true) -> "opus"
                    mime.contains("mp4", true) || mime.contains("m4a", true) -> "m4a"
                    else -> "mp3"
                }
                val kbps = s.averageBitrate.coerceAtLeast(128)
                val est = ShareMediaLinkParser.estimateSizeBytes(kbps * 1000L, durationSec)
                ShareFormatOption(
                    id = "sc_aud_$idx",
                    category = ShareFormatCategory.MUSIC,
                    title = "Audio ${ext.uppercase(Locale.US)} (${kbps}K)",
                    subtitle = "Direct SoundCloud audio stream",
                    badge = if (idx == extractor.audioStreams.lastIndex) "Best" else null,
                    estimatedBytes = est,
                    url = s.content,
                    mimeType = mime,
                    extension = ext,
                    bitrateKbps = kbps,
                    isRecommended = idx == extractor.audioStreams.lastIndex
                )
            }

        val imageOptions = if (thumb.isNotBlank()) {
            listOf(
                ShareFormatOption(
                    id = "sc_img",
                    category = ShareFormatCategory.IMAGE,
                    title = "Track Artwork (HD)",
                    subtitle = "500×500 Cover Image",
                    badge = "HD",
                    url = thumb,
                    mimeType = "image/jpeg",
                    extension = "jpg"
                )
            )
        } else emptyList()

        return ResolvedShareMedia(
            sourceUrl = url,
            platform = SharePlatform.SOUNDCLOUD,
            title = title,
            author = author,
            thumbnailUrl = thumb,
            durationSeconds = durationSec,
            musicOptions = musicOptions,
            imageOptions = imageOptions
        )
    }

    private fun resolveWebOrSocial(url: String, platform: SharePlatform): ResolvedShareMedia {
        // 1. Check if the shared URL points directly to a media file (mp4/mp3/jpg/png/webp)
        val directInfo = probeDirectMedia(url)
        if (directInfo != null) {
            val (mime, sizeBytes) = directInfo
            val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "media" }
            return when {
                mime.startsWith("video/") -> ResolvedShareMedia(
                    sourceUrl = url,
                    platform = platform,
                    title = fileName,
                    videoOptions = listOf(
                        ShareFormatOption(
                            id = "direct_vid",
                            category = ShareFormatCategory.VIDEO,
                            title = "Original Video",
                            subtitle = mime.uppercase(Locale.US),
                            badge = "Best",
                            estimatedBytes = sizeBytes,
                            url = url,
                            mimeType = mime,
                            extension = extFromMime(mime, "mp4"),
                            isRecommended = true
                        )
                    ),
                    musicOptions = listOf(
                        ShareFormatOption(
                            id = "direct_vid_audio",
                            category = ShareFormatCategory.MUSIC,
                            title = "Extract Audio (M4A)",
                            subtitle = "Original audio track from video",
                            badge = "Audio",
                            estimatedBytes = if (sizeBytes > 0) sizeBytes / 5 else -1L,
                            url = url,
                            mimeType = "audio/mp4",
                            extension = "m4a",
                            extractAudioOnlyFromVideo = true
                        )
                    )
                )
                mime.startsWith("audio/") -> ResolvedShareMedia(
                    sourceUrl = url,
                    platform = platform,
                    title = fileName,
                    musicOptions = listOf(
                        ShareFormatOption(
                            id = "direct_aud",
                            category = ShareFormatCategory.MUSIC,
                            title = "Original Audio",
                            subtitle = mime.uppercase(Locale.US),
                            badge = "Best",
                            estimatedBytes = sizeBytes,
                            url = url,
                            mimeType = mime,
                            extension = extFromMime(mime, "mp3"),
                            isRecommended = true
                        )
                    )
                )
                else -> ResolvedShareMedia(
                    sourceUrl = url,
                    platform = platform,
                    title = fileName,
                    thumbnailUrl = url,
                    imageOptions = listOf(
                        ShareFormatOption(
                            id = "direct_img",
                            category = ShareFormatCategory.IMAGE,
                            title = "Original Image",
                            subtitle = mime.uppercase(Locale.US),
                            badge = "HD",
                            estimatedBytes = sizeBytes,
                            url = url,
                            mimeType = mime,
                            extension = extFromMime(mime, "jpg"),
                            isRecommended = true
                        )
                    )
                )
            }
        }

        // 2. Fetch page HTML (with mobile/desktop fallback for Instagram / Facebook)
        var parsed = fetchAndParseHtml(url, DESKTOP_UA, platform)
        if (parsed.hdVideoUrls.isEmpty() && parsed.sdVideoUrls.isEmpty() &&
            (platform == SharePlatform.FACEBOOK || platform == SharePlatform.INSTAGRAM)
        ) {
            val mobileParsed = fetchAndParseHtml(url, MOBILE_UA, platform)
            if (mobileParsed.hdVideoUrls.isNotEmpty() || mobileParsed.sdVideoUrls.isNotEmpty() ||
                (parsed.imageUrls.isEmpty() && mobileParsed.imageUrls.isNotEmpty())
            ) {
                parsed = mobileParsed
            }
        }

        // For Facebook, also try mbasic/www rewrite if still no video URL
        if (parsed.hdVideoUrls.isEmpty() && parsed.sdVideoUrls.isEmpty() && platform == SharePlatform.FACEBOOK) {
            val altUrl = url.replace("://m.facebook.com", "://www.facebook.com")
                .replace("://fb.watch/", "://www.facebook.com/watch/")
            if (altUrl != url) {
                val altParsed = fetchAndParseHtml(altUrl, DESKTOP_UA, platform)
                if (altParsed.hdVideoUrls.isNotEmpty() || altParsed.sdVideoUrls.isNotEmpty()) {
                    parsed = altParsed
                }
            }
        }

        val videoOptions = ArrayList<ShareFormatOption>()
        parsed.hdVideoUrls.forEachIndexed { idx, vUrl ->
            videoOptions.add(
                ShareFormatOption(
                    id = "web_hd_$idx",
                    category = ShareFormatCategory.VIDEO,
                    title = if (idx == 0) "High quality (HD)" else "HD Stream #${idx + 1}",
                    subtitle = "${platform.displayName} video with audio",
                    badge = if (idx == 0) "Best" else "HD",
                    url = vUrl,
                    mimeType = "video/mp4",
                    extension = if (vUrl.contains(".webm", true)) "webm" else "mp4",
                    heightPx = 1080,
                    isRecommended = idx == 0
                )
            )
        }
        parsed.sdVideoUrls.forEachIndexed { idx, vUrl ->
            videoOptions.add(
                ShareFormatOption(
                    id = "web_sd_$idx",
                    category = ShareFormatCategory.VIDEO,
                    title = if (idx == 0) "Standard (SD)" else "Video Stream #${idx + 1}",
                    subtitle = "Normal quality for quick play",
                    badge = null,
                    url = vUrl,
                    mimeType = "video/mp4",
                    extension = if (vUrl.contains(".webm", true)) "webm" else "mp4",
                    heightPx = 480,
                    isRecommended = videoOptions.isEmpty() && idx == 0
                )
            )
        }

        val musicOptions = ArrayList<ShareFormatOption>()
        parsed.audioUrls.forEachIndexed { idx, aUrl ->
            musicOptions.add(
                ShareFormatOption(
                    id = "web_aud_$idx",
                    category = ShareFormatCategory.MUSIC,
                    title = "Original Audio",
                    subtitle = "${platform.displayName} direct audio stream",
                    badge = if (idx == 0) "Best" else null,
                    url = aUrl,
                    mimeType = if (aUrl.contains(".m4a", true)) "audio/mp4" else "audio/mpeg",
                    extension = if (aUrl.contains(".m4a", true)) "m4a" else "mp3",
                    isRecommended = videoOptions.isEmpty() && idx == 0
                )
            )
        }
        // Offer audio extraction from the highest quality video when no separate audio stream exists
        if (musicOptions.isEmpty() && videoOptions.isNotEmpty()) {
            val bestVid = videoOptions.first()
            musicOptions.add(
                ShareFormatOption(
                    id = "web_extract_audio",
                    category = ShareFormatCategory.MUSIC,
                    title = "Extract Audio (M4A)",
                    subtitle = "Original audio track from ${platform.displayName} video",
                    badge = "A→M4A",
                    url = bestVid.url,
                    mimeType = "audio/mp4",
                    extension = "m4a",
                    extractAudioOnlyFromVideo = true
                )
            )
        }

        val imageOptions = parsed.imageUrls.mapIndexed { idx, imgUrl ->
            val ext = when {
                imgUrl.contains(".png", true) -> "png"
                imgUrl.contains(".webp", true) -> "webp"
                else -> "jpg"
            }
            ShareFormatOption(
                id = "web_img_$idx",
                category = ShareFormatCategory.IMAGE,
                title = if (idx == 0) "Original Image / Cover" else "Image #${idx + 1}",
                subtitle = "${platform.displayName} high-res image",
                badge = if (idx == 0) "HD" else null,
                url = imgUrl,
                mimeType = when (ext) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                },
                extension = ext,
                isRecommended = videoOptions.isEmpty() && musicOptions.isEmpty() && idx == 0
            )
        }

        val restricted = videoOptions.isEmpty() && (platform == SharePlatform.INSTAGRAM || platform == SharePlatform.FACEBOOK)
        val notice = when {
            restricted && imageOptions.isNotEmpty() ->
                "${platform.displayName} didn't expose a direct public video stream for this link. You can still save the cover image or tap Open in Browser to play & download it while signed in."
            restricted ->
                "${platform.displayName} requires sign-in to access this post. Tap Open in Browser to sign in and download directly from the page."
            videoOptions.isEmpty() && musicOptions.isEmpty() && imageOptions.isEmpty() ->
                "No direct downloadable media tags were found on this page. Tap Open in Browser to load the page and capture media."
            else -> null
        }

        return ResolvedShareMedia(
            sourceUrl = url,
            platform = platform,
            title = parsed.title,
            author = parsed.author,
            thumbnailUrl = parsed.imageUrls.firstOrNull().orEmpty(),
            musicOptions = musicOptions,
            videoOptions = videoOptions,
            imageOptions = imageOptions,
            noticeMessage = notice,
            isLoginOrRestrictionLikely = restricted
        )
    }

    private fun probeDirectMedia(url: String): Pair<String, Long>? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", DESKTOP_UA)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val mime = resp.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.US)
                if (mime.startsWith("video/") || mime.startsWith("audio/") || mime.startsWith("image/")) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    mime to len
                } else null
            }
        }.getOrNull()
    }

    private fun fetchAndParseHtml(
        url: String,
        userAgent: String,
        platform: SharePlatform
    ): ShareMediaHtmlExtractor.ParsedWebMedia {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    ShareMediaHtmlExtractor.ParsedWebMedia(platform.displayName, "", emptyList(), emptyList(), emptyList(), emptyList())
                } else {
                    ShareMediaHtmlExtractor.parse(body, platform)
                }
            }
        }.getOrElse {
            ShareMediaHtmlExtractor.ParsedWebMedia(platform.displayName, "", emptyList(), emptyList(), emptyList(), emptyList())
        }
    }

    suspend fun downloadFormat(
        media: ResolvedShareMedia,
        option: ShareFormatOption,
        onProgress: (ShareDownloadProgress.Running) -> Unit
    ): Result<ShareDownloadProgress.Success> = withContext(Dispatchers.IO) {
        val tempFiles = ArrayList<File>()
        try {
            val safeBase = ShareMediaLinkParser.sanitizeFileName(media.title, "gala_media")
            val suffix = if (option.category == ShareFormatCategory.VIDEO && option.heightPx > 0) "_${option.heightPx}p" else ""
            val finalFileName = "${safeBase}${suffix}.${option.extension}"

            val readyFile: File
            val finalMime: String

            if (!option.separateAudioUrl.isNullOrBlank()) {
                // Download video track + highest-quality audio track, then merge losslessly via MediaMuxer!
                val vTemp = File(tempDir, "vid_${System.currentTimeMillis()}.${option.extension}")
                val aExt = if (option.separateAudioMime.orEmpty().contains("webm", true)) "webm" else "m4a"
                val aTemp = File(tempDir, "aud_${System.currentTimeMillis()}.$aExt")
                val outTemp = File(tempDir, "mux_${System.currentTimeMillis()}.${option.extension}")
                tempFiles.addAll(listOf(vTemp, aTemp, outTemp))

                onProgress(ShareDownloadProgress.Running("Downloading video…", 0.04f))
                downloadToFile(option.url, vTemp, media.sourceUrl) { done, total, speed, eta ->
                    val frac = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                    onProgress(
                        ShareDownloadProgress.Running(
                            label = "Downloading video…",
                            progress = 0.04f + frac * 0.56f,
                            bytesDownloaded = done,
                            totalBytes = total,
                            speedBytesPerSec = speed,
                            etaSeconds = eta
                        )
                    )
                }
                onProgress(ShareDownloadProgress.Running("Downloading audio…", 0.62f))
                downloadToFile(option.separateAudioUrl, aTemp, media.sourceUrl) { done, total, speed, eta ->
                    val frac = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                    onProgress(
                        ShareDownloadProgress.Running(
                            label = "Downloading audio…",
                            progress = 0.62f + frac * 0.22f,
                            bytesDownloaded = done,
                            totalBytes = total,
                            speedBytesPerSec = speed,
                            etaSeconds = eta
                        )
                    )
                }
                onProgress(ShareDownloadProgress.Running("Merging highest quality A+V…", 0.88f))
                val outputFormat = if (option.extension.equals("webm", true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                } else {
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                }
                muxVideoAndAudio(vTemp, aTemp, outTemp, outputFormat)
                readyFile = outTemp
                finalMime = option.mimeType
            } else if (option.extractAudioOnlyFromVideo) {
                val vTemp = File(tempDir, "src_${System.currentTimeMillis()}.mp4")
                val aOut = File(tempDir, "ext_${System.currentTimeMillis()}.m4a")
                tempFiles.addAll(listOf(vTemp, aOut))

                onProgress(ShareDownloadProgress.Running("Downloading source video…", 0.05f))
                downloadToFile(option.url, vTemp, media.sourceUrl) { done, total, speed, eta ->
                    val frac = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                    onProgress(
                        ShareDownloadProgress.Running(
                            label = "Downloading source video…",
                            progress = 0.05f + frac * 0.75f,
                            bytesDownloaded = done,
                            totalBytes = total,
                            speedBytesPerSec = speed,
                            etaSeconds = eta
                        )
                    )
                }
                onProgress(ShareDownloadProgress.Running("Extracting audio track…", 0.84f))
                extractAudioTrack(vTemp, aOut)
                readyFile = aOut
                finalMime = "audio/mp4"
            } else {
                val singleTemp = File(tempDir, "dl_${System.currentTimeMillis()}.${option.extension}")
                tempFiles.add(singleTemp)
                val label = when (option.category) {
                    ShareFormatCategory.MUSIC -> "Downloading audio…"
                    ShareFormatCategory.VIDEO -> "Downloading video…"
                    ShareFormatCategory.IMAGE -> "Downloading image…"
                }
                onProgress(ShareDownloadProgress.Running(label, 0.05f))
                downloadToFile(option.url, singleTemp, media.sourceUrl) { done, total, speed, eta ->
                    val frac = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                    onProgress(
                        ShareDownloadProgress.Running(
                            label = label,
                            progress = 0.05f + frac * 0.85f,
                            bytesDownloaded = done,
                            totalBytes = total,
                            speedBytesPerSec = speed,
                            etaSeconds = eta
                        )
                    )
                }
                readyFile = singleTemp
                finalMime = option.mimeType
            }

            coroutineContext.ensureActive()
            onProgress(ShareDownloadProgress.Running("Saving to device…", 0.94f))
            val (contentUri, displayPath) = saveToDeviceMediaStore(
                sourceFile = readyFile,
                fileName = finalFileName,
                mimeType = finalMime,
                category = option.category
            )

            // Record inside Gala Browser downloads table for easy history access
            runCatching {
                GalaDatabase.getInstance(appContext).browserDao().insertDownload(
                    BrowserDownloadEntity(
                        fileName = finalFileName,
                        url = media.sourceUrl,
                        mimeType = finalMime,
                        subfolder = "Gala Player",
                        status = "COMPLETED",
                        bytesDownloaded = readyFile.length(),
                        totalBytes = readyFile.length(),
                        localUri = contentUri,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            }

            onProgress(ShareDownloadProgress.Running("Saved!", 1f))
            Result.success(
                ShareDownloadProgress.Success(
                    fileName = finalFileName,
                    displayPath = displayPath,
                    contentUri = contentUri,
                    mimeType = finalMime
                )
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Share download failed", t)
            Result.failure(Exception(t.message ?: "Download failed."))
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun downloadSubtitle(
        media: ResolvedShareMedia,
        subtitle: ShareSubtitleOption,
        onProgress: (ShareDownloadProgress.Running) -> Unit
    ): Result<ShareDownloadProgress.Success> = withContext(Dispatchers.IO) {
        val temp = File(tempDir, "sub_${System.currentTimeMillis()}.${subtitle.formatExtension}")
        try {
            val safeBase = ShareMediaLinkParser.sanitizeFileName(media.title, "subtitles")
            val code = subtitle.languageCode.ifBlank { "cc" }.replace(Regex("[^A-Za-z0-9_-]"), "")
            val fileName = "${safeBase}_${code}.${subtitle.formatExtension}"
            onProgress(ShareDownloadProgress.Running("Downloading subtitles…", 0.25f))
            downloadToFile(subtitle.url, temp, media.sourceUrl) { done, total, speed, eta ->
                val frac = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                onProgress(
                    ShareDownloadProgress.Running(
                        label = "Downloading subtitles…",
                        progress = 0.25f + frac * 0.65f,
                        bytesDownloaded = done,
                        totalBytes = total,
                        speedBytesPerSec = speed,
                        etaSeconds = eta
                    )
                )
            }
            val mime = if (subtitle.formatExtension.equals("srt", true)) "application/x-subrip" else "text/vtt"
            val (contentUri, displayPath) = saveToDownloadsCollection(temp, fileName, mime)
            Result.success(ShareDownloadProgress.Success(fileName, displayPath, contentUri, mime))
        } catch (t: Throwable) {
            Result.failure(Exception(t.message ?: "Subtitle download failed."))
        } finally {
            runCatching { temp.delete() }
        }
    }

    private suspend fun downloadToFile(
        url: String,
        targetFile: File,
        referer: String,
        onTelemetry: (downloaded: Long, total: Long, speedBps: Long, etaSeconds: Long) -> Unit
    ) {
        val isGoogleCdn = url.contains("googlevideo.com", ignoreCase = true)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "*/*")
            .apply {
                if (!isGoogleCdn && referer.startsWith("http")) header("Referer", referer)
            }
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Server returned HTTP ${resp.code}")
            }
            val body = resp.body ?: error("Empty response body")
            val total = body.contentLength()
            var emaSpeed = 0L
            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var readTotal = 0L
                    var lastSampleMs = System.currentTimeMillis()
                    var lastSampleBytes = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        val now = System.currentTimeMillis()
                        val dt = now - lastSampleMs
                        if (dt >= 220L) {
                            val instSpeed = ((readTotal - lastSampleBytes) * 1000L) / dt.coerceAtLeast(1L)
                            emaSpeed = if (emaSpeed <= 0L) instSpeed else ((emaSpeed * 6L + instSpeed * 4L) / 10L)
                            lastSampleMs = now
                            lastSampleBytes = readTotal
                            val eta = DownloadTelemetryPolicy.estimateEtaSeconds(readTotal, total, emaSpeed)
                            onTelemetry(readTotal, total, emaSpeed, eta)
                        }
                    }
                    output.flush()
                    onTelemetry(readTotal, if (total > 0L) total else readTotal, emaSpeed, 0L)
                }
            }
        }
        if (targetFile.length() == 0L) error("Downloaded file was empty")
    }

    private fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        outputFormat: Int
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val vTrackIndex = findTrackIndex(videoExtractor, "video/")
            val aTrackIndex = findTrackIndex(audioExtractor, "audio/")
            if (vTrackIndex < 0) error("No video track found to merge")
            if (aTrackIndex < 0) error("No audio track found to merge")

            videoExtractor.selectTrack(vTrackIndex)
            audioExtractor.selectTrack(aTrackIndex)

            val vFormat = videoExtractor.getTrackFormat(vTrackIndex)
            val aFormat = audioExtractor.getTrackFormat(aTrackIndex)

            muxer = MediaMuxer(outputFile.absolutePath, outputFormat)
            val muxVideoTrack = muxer.addTrack(vFormat)
            val muxAudioTrack = muxer.addTrack(aFormat)
            muxer.start()

            val bufferSize = maxOf(
                vFormat.getIntegerOrDefault(MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * 1024),
                aFormat.getIntegerOrDefault(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024),
                512 * 1024
            )
            val buffer = ByteBuffer.allocateDirect(bufferSize)
            val info = MediaCodec.BufferInfo()

            copySamples(videoExtractor, muxer, muxVideoTrack, buffer, info)
            copySamples(audioExtractor, muxer, muxAudioTrack, buffer, info)

            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun extractAudioTrack(sourceVideoFile: File, outputAudioFile: File) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(sourceVideoFile.absolutePath)
            val aTrackIndex = findTrackIndex(extractor, "audio/")
            if (aTrackIndex < 0) error("This video has no audio track")
            extractor.selectTrack(aTrackIndex)
            val aFormat = extractor.getTrackFormat(aTrackIndex)

            muxer = MediaMuxer(outputAudioFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(aFormat)
            muxer.start()

            val buffer = ByteBuffer.allocateDirect(
                maxOf(aFormat.getIntegerOrDefault(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024), 256 * 1024)
            )
            copySamples(extractor, muxer, muxTrack, buffer, MediaCodec.BufferInfo())
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun copySamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        muxTrackIndex: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ) {
        var lastPtsUs = -1L
        while (true) {
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            var pts = extractor.sampleTime
            if (pts < 0L) pts = (lastPtsUs + 1L).coerceAtLeast(0L)
            if (pts <= lastPtsUs) pts = lastPtsUs + 1L
            lastPtsUs = pts

            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = pts
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(muxTrackIndex, buffer, info)
            extractor.advance()
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(default) else default

    private fun saveToDeviceMediaStore(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        category: ShareFormatCategory
    ): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val (collection, relativeDir, labelDir) = when (category) {
                ShareFormatCategory.IMAGE -> Triple(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_PICTURES}/Gala Player",
                    "Pictures/Gala Player"
                )
                ShareFormatCategory.MUSIC -> Triple(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_MUSIC}/Gala Player",
                    "Music/Gala Player"
                )
                ShareFormatCategory.VIDEO -> Triple(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_MOVIES}/Gala Player",
                    "Movies/Gala Player"
                )
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val inserted = runCatching {
                val uri = resolver.insert(collection, values) ?: error("MediaStore insert failed")
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("Cannot open output stream")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString() to "$labelDir/$fileName"
            }.getOrNull()
            if (inserted != null) return inserted
            return saveToDownloadsCollection(sourceFile, fileName, mimeType)
        }
        return saveLegacyPublicFile(sourceFile, fileName, mimeType)
    }

    private fun saveToDownloadsCollection(
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Gala Player")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create Downloads entry")
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: error("Could not write to Downloads")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri.toString() to "Downloads/Gala Player/$fileName"
        }
        return saveLegacyPublicFile(sourceFile, fileName, mimeType)
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyPublicFile(sourceFile: File, fileName: String, mimeType: String): Pair<String, String> {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Gala Player"
        ).apply { if (!exists()) mkdirs() }
        val target = File(dir, fileName)
        sourceFile.copyTo(target, overwrite = true)
        MediaScannerConnection.scanFile(appContext, arrayOf(target.absolutePath), arrayOf(mimeType), null)
        return Uri.fromFile(target).toString() to "Downloads/Gala Player/$fileName"
    }

    private fun extFromMime(mime: String, fallback: String): String = when {
        mime.contains("webm") -> "webm"
        mime.contains("mp4") -> "mp4"
        mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
        mime.contains("m4a") || mime.contains("aac") -> "m4a"
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        else -> fallback
    }
}
