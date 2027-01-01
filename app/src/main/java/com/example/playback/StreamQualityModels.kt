package com.example.playback

import android.media.MediaCodecList
import androidx.media3.common.MimeTypes
import java.util.Locale

/**
 * Independent video resolution preference.
 * Default is [P720_HD] (maximum 1280 × 720, never upscales lower-resolution sources).
 */
enum class VideoQualityPreference(
    val label: String,
    val shortLabel: String,
    val maxWidth: Int,
    val maxHeight: Int
) {
    AUTO("Auto", "Auto", 1280, 720),
    P360("360p", "360p", 640, 360),
    P480("480p", "480p", 854, 480),
    P720_HD("720p HD", "720p HD", 1280, 720);

    companion object {
        val DEFAULT = P720_HD

        fun fromStorage(raw: String?): VideoQualityPreference =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * Independent audio quality preference.
 * Default is [HIGHEST_AVAILABLE], always chosen independently of video resolution.
 */
enum class AudioQualityPreference(
    val label: String,
    val shortLabel: String
) {
    AUTO("Auto", "Auto"),
    HIGHEST_AVAILABLE("Highest Available", "Highest"),
    DATA_SAVER("Data Saver", "Saver");

    companion object {
        val DEFAULT = HIGHEST_AVAILABLE

        fun fromStorage(raw: String?): AudioQualityPreference =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * Lightweight, testable description of a source audio stream candidate.
 */
data class AudioStreamCandidate(
    val url: String,
    val mimeType: String,
    val formatName: String = "",
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val bitrateBps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val isProgressive: Boolean = true,
    val isHls: Boolean = false,
    val isDrc: Boolean = false,
    val itag: Int = -1
) {
    val effectiveBitrateKbps: Int
        get() = when {
            bitrateKbps > 0 -> bitrateKbps
            bitrateBps > 0 -> bitrateBps / 1000
            else -> 0
        }

    val isLossless: Boolean
        get() = StreamQualitySelectionPolicy.isLosslessFormat(mimeType, formatName, codec)
}

/**
 * Lightweight, testable description of a source video stream candidate.
 */
data class VideoStreamCandidate(
    val url: String,
    val mimeType: String,
    val formatName: String = "",
    val codec: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val bitrateBps: Int = 0,
    val isVideoOnly: Boolean = false,
    val itag: Int = -1
) {
    val effectiveMaxDimension: Int get() = maxOf(width, height)
    val effectiveMinDimension: Int get() = when {
        width > 0 && height > 0 -> minOf(width, height)
        else -> maxOf(width, height)
    }
}

/**
 * Actual playback stream quality information shown in the optional Playback Quality panel.
 * Fields default to 0 / blank when unavailable — never populated with fabricated estimates.
 */
data class ActivePlaybackQualityInfo(
    val isLocalFile: Boolean = false,
    val isYouTubeIframe: Boolean = false,
    val hasVideo: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodec: String = "",
    val videoMimeType: String = "",
    val audioCodec: String = "",
    val audioMimeType: String = "",
    val audioBitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val isLossless: Boolean = false,
    val deliveryModeLabel: String = "",
    val selectedVideoQuality: VideoQualityPreference = VideoQualityPreference.DEFAULT,
    val selectedAudioQuality: AudioQualityPreference = AudioQualityPreference.DEFAULT,
    val isActualDecoderInfo: Boolean = false,
    val bufferedPositionMs: Long = 0L,
    val bufferedPercent: Int = 0,
    val connectionTypeLabel: String = "",
    val cacheStatusLabel: String = ""
) {
    val isTrueHdVideo: Boolean
        get() = StreamQualitySelectionPolicy.isTrueHd(videoWidth, videoHeight)

    val videoResolutionLabel: String
        get() = when {
            isYouTubeIframe -> "Managed by YT Music"
            !hasVideo || (videoWidth <= 0 && videoHeight <= 0) -> if (hasVideo) "—" else "Audio only"
            videoWidth > 0 && videoHeight > 0 -> {
                val tier = if (isTrueHdVideo) "HD" else "${minOf(videoWidth, videoHeight)}p"
                "${videoWidth} × ${videoHeight} ($tier)"
            }
            videoHeight > 0 -> if (videoHeight >= 720) "${videoHeight}p HD" else "${videoHeight}p"
            else -> "${videoWidth}w"
        }

    val audioCodecLabel: String
        get() = when {
            isYouTubeIframe -> "Managed by YT Music"
            else -> StreamQualitySelectionPolicy.friendlyCodecName(audioMimeType, audioCodec)
                .ifBlank { "—" }
        }

    val audioBitrateLabel: String
        get() = when {
            audioBitrateKbps > 0 -> "$audioBitrateKbps kbps"
            else -> "—"
        }

    val sampleRateLabel: String
        get() = when {
            sampleRateHz > 0 -> String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)
            else -> "—"
        }

    val channelConfigLabel: String
        get() = StreamQualitySelectionPolicy.formatChannelLayout(channelCount)

    val fidelityLabel: String
        get() = when {
            isYouTubeIframe -> "Adaptive (lossy)"
            isLossless -> "Lossless source"
            audioCodec.isNotBlank() || audioMimeType.isNotBlank() -> "Lossy source"
            else -> "—"
        }

    val bufferLabel: String
        get() = when {
            isLocalFile -> "Local file (100%)"
            isYouTubeIframe -> "Managed by YT Music"
            bufferedPercent > 0 -> "$bufferedPercent% buffered"
            else -> "Buffering…"
        }

    val networkAndCacheLabel: String
        get() = listOfNotNull(
            connectionTypeLabel.takeIf { it.isNotBlank() },
            cacheStatusLabel.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { "—" }
}

/**
 * Pure, deterministic stream-selection policy keeping audio quality and video resolution
 * completely independent.
 */
object StreamQualitySelectionPolicy {

    private const val DATA_SAVER_MAX_AUDIO_KBPS = 96

    private val LOSSLESS_TOKENS = setOf("flac", "alac", "wav", "x-wav", "wave", "aiff", "x-aiff", "pcm", "lpcm")

    fun isLosslessFormat(mimeType: String, formatName: String = "", codec: String = ""): Boolean {
        val m = mimeType.lowercase(Locale.ROOT)
        val f = formatName.lowercase(Locale.ROOT)
        val c = codec.lowercase(Locale.ROOT)
        // Strict: Opus/AAC/M4A/MP3/Vorbis are NEVER lossless.
        if (m.contains("opus") || c.contains("opus") ||
            m.contains("mp4a") || c.contains("mp4a") || m.contains("aac") || c.contains("aac") ||
            m.contains("mpeg") || m.contains("mp3") || f == "mp3" ||
            m.contains("vorbis") || c.contains("vorbis") || f == "ogg" ||
            (f == "m4a" && !c.contains("alac"))
        ) {
            return false
        }
        return LOSSLESS_TOKENS.any { token ->
            m.contains(token) || f == token || c.contains(token)
        }
    }

    /** True HD strictly requires at least 720p vertical or 1280px horizontal resolution. Never upscaled. */
    fun isTrueHd(width: Int, height: Int): Boolean =
        height >= 720 || width >= 1280

    fun formatChannelLayout(channels: Int): String = when (channels) {
        1 -> "Mono (1.0)"
        2 -> "Stereo (2.0)"
        3 -> "2.1"
        4 -> "Quad (4.0)"
        6 -> "5.1 Surround"
        8 -> "7.1 Surround"
        in 1..32 -> "$channels ch"
        else -> "—"
    }

    fun friendlyCodecName(mimeType: String, rawCodec: String = ""): String {
        val m = mimeType.lowercase(Locale.ROOT)
        val c = rawCodec.lowercase(Locale.ROOT)
        return when {
            c.contains("opus") || m.contains("opus") -> "Opus"
            c.contains("vorbis") || m.contains("vorbis") || m.contains("ogg") -> "Vorbis"
            c.contains("flac") || m.contains("flac") -> "FLAC"
            c.contains("alac") || m.contains("alac") -> "ALAC"
            m.contains("wav") || c.contains("pcm") -> "PCM / WAV"
            c.contains("aiff") || m.contains("aiff") -> "AIFF"
            c.contains("mp4a") || c.contains("aac") || m.contains("mp4a") || m.contains("aac") || m == "audio/mp4" -> "AAC"
            m.contains("mpeg") || c.contains("mp3") -> "MP3"
            c.contains("av01") || m.contains("av01") -> "AV1"
            c.contains("vp09") || c.contains("vp9") || m.contains("vp9") -> "VP9"
            c.contains("avc1") || c.contains("h264") || m.contains("avc") -> "H.264"
            rawCodec.isNotBlank() -> rawCodec.uppercase(Locale.ROOT)
            mimeType.isNotBlank() -> mimeType.substringAfter('/').uppercase(Locale.ROOT)
            else -> ""
        }
    }

    private fun codecTieRank(candidate: AudioStreamCandidate): Int {
        val m = candidate.mimeType.lowercase(Locale.ROOT)
        val c = candidate.codec.lowercase(Locale.ROOT)
        val f = candidate.formatName.lowercase(Locale.ROOT)
        return when {
            candidate.isLossless -> 50
            c.contains("opus") || m.contains("opus") || f == "opus" -> 40
            c.contains("mp4a") || c.contains("aac") || m.contains("mp4a") || m.contains("aac") || f == "m4a" -> 38
            c.contains("vorbis") || m.contains("vorbis") || f == "ogg" -> 30
            m.contains("webm") || f == "webm" -> 28
            m.contains("mpeg") || f == "mp3" -> 15
            else -> 10
        }
    }

    /**
     * Ranks candidate audio streams independently of video resolution.
     * - [AudioQualityPreference.HIGHEST_AVAILABLE] / [AudioQualityPreference.AUTO]:
     *   compatible lossless first, then highest actual bitrate, preferring non-DRC,
     *   higher sample rate/channels, and modern codecs (Opus / AAC) on ties.
     * - [AudioQualityPreference.DATA_SAVER]:
     *   prefers efficient compatible codecs (Opus/AAC) at <= 96 kbps (highest within cap),
     *   falling back to the lowest available compatible bitrate if all exceed 96 kbps.
     */
    fun rankAudioCandidates(
        candidates: List<AudioStreamCandidate>,
        preference: AudioQualityPreference,
        isMimeSupported: (String) -> Boolean = { true }
    ): List<AudioStreamCandidate> {
        val valid = candidates.filter { it.url.isNotBlank() }
        if (valid.isEmpty()) return emptyList()

        val compatible = valid.filter { candidate ->
            val probeMime = resolveAudioProbeMime(candidate)
            probeMime.isBlank() || isMimeSupported(probeMime)
        }
        val pool = compatible.ifEmpty { valid }

        return when (preference) {
            AudioQualityPreference.DATA_SAVER -> {
                val withinCap = pool.filter { it.effectiveBitrateKbps in 1..DATA_SAVER_MAX_AUDIO_KBPS }
                if (withinCap.isNotEmpty()) {
                    val overCap = pool.filter { it !in withinCap }
                    withinCap.sortedWith(
                        compareByDescending<AudioStreamCandidate> { codecTieRank(it) >= 38 }
                            .thenByDescending { it.effectiveBitrateKbps }
                            .thenByDescending { !it.isDrc }
                            .thenByDescending { codecTieRank(it) }
                    ) + overCap.sortedBy { it.effectiveBitrateKbps.takeIf { b -> b > 0 } ?: Int.MAX_VALUE }
                } else {
                    pool.sortedWith(
                        compareBy<AudioStreamCandidate> {
                            it.effectiveBitrateKbps.takeIf { b -> b > 0 } ?: Int.MAX_VALUE
                        }.thenByDescending { codecTieRank(it) }
                    )
                }
            }
            AudioQualityPreference.AUTO,
            AudioQualityPreference.HIGHEST_AVAILABLE -> {
                pool.sortedWith(
                    compareByDescending<AudioStreamCandidate> { it.isLossless }
                        .thenByDescending { it.isProgressive }
                        .thenByDescending { it.effectiveBitrateKbps }
                        .thenByDescending { !it.isDrc }
                        .thenByDescending { it.sampleRateHz }
                        .thenByDescending { it.channelCount }
                        .thenByDescending { codecTieRank(it) }
                )
            }
        }
    }

    fun selectBestAudio(
        candidates: List<AudioStreamCandidate>,
        preference: AudioQualityPreference,
        isMimeSupported: (String) -> Boolean = { true }
    ): AudioStreamCandidate? = rankAudioCandidates(candidates, preference, isMimeSupported).firstOrNull()

    /**
     * Selects the best video stream up to the user's resolution cap (default 1280 × 720).
     * Never upscales or invents resolution; gracefully falls back to lower-resolution sources
     * when the cap isn't available, or the lowest available resolution if every stream exceeds cap.
     */
    fun selectBestVideo(
        candidates: List<VideoStreamCandidate>,
        preference: VideoQualityPreference,
        isMimeSupported: (String) -> Boolean = { true }
    ): VideoStreamCandidate? {
        val valid = candidates.filter { it.url.isNotBlank() }
        if (valid.isEmpty()) return null

        val compatible = valid.filter { candidate ->
            val probeMime = resolveVideoProbeMime(candidate)
            probeMime.isBlank() || isMimeSupported(probeMime)
        }
        val pool = compatible.ifEmpty { valid }

        val maxW = preference.maxWidth
        val maxH = preference.maxHeight
        val maxLong = maxOf(maxW, maxH)
        val maxShort = minOf(maxW, maxH)

        fun fitsWithinCap(v: VideoStreamCandidate): Boolean {
            if (v.width > 0 && v.height > 0) {
                return v.effectiveMaxDimension <= maxLong && v.effectiveMinDimension <= maxShort
            }
            if (v.height > 0) return v.height <= maxShort
            if (v.width > 0) return v.width <= maxLong
            return true
        }

        fun videoCodecRank(v: VideoStreamCandidate): Int {
            val m = v.mimeType.lowercase(Locale.ROOT)
            val c = v.codec.lowercase(Locale.ROOT)
            val f = v.formatName.lowercase(Locale.ROOT)
            return when {
                c.contains("av01") || c.contains("av1") || m.contains("av01") -> 18
                c.contains("vp9") || c.contains("vp09") || m.contains("vp9") || m.contains("webm") || f == "webm" -> 22
                c.contains("avc") || c.contains("h264") || m.contains("mp4") || f == "mp4" -> 30
                else -> 10
            }
        }

        val withinCap = pool.filter { fitsWithinCap(it) }
        return if (withinCap.isNotEmpty()) {
            withinCap.sortedWith(
                compareByDescending<VideoStreamCandidate> { it.effectiveMinDimension }
                    .thenByDescending { it.effectiveMaxDimension }
                    .thenByDescending { videoCodecRank(it) }
                    .thenByDescending { it.fps.coerceAtMost(60) }
                    .thenByDescending { it.bitrateBps }
            ).firstOrNull()
        } else {
            // If every source stream exceeds the requested cap, pick the smallest above-cap stream.
            pool.sortedWith(
                compareBy<VideoStreamCandidate> {
                    it.effectiveMinDimension.takeIf { d -> d > 0 } ?: Int.MAX_VALUE
                }.thenByDescending { videoCodecRank(it) }
            ).firstOrNull()
        }
    }

    internal fun resolveAudioProbeMime(candidate: AudioStreamCandidate): String {
        val m = candidate.mimeType.lowercase(Locale.ROOT)
        val c = candidate.codec.lowercase(Locale.ROOT)
        val f = candidate.formatName.lowercase(Locale.ROOT)
        return when {
            c.contains("opus") || m.contains("opus") || f == "opus" -> MimeTypes.AUDIO_OPUS
            c.contains("vorbis") || m.contains("vorbis") || f == "ogg" -> MimeTypes.AUDIO_VORBIS
            c.contains("flac") || m.contains("flac") || f == "flac" -> MimeTypes.AUDIO_FLAC
            c.contains("alac") || m.contains("alac") || f == "alac" -> MimeTypes.AUDIO_ALAC
            c.contains("mp4a") || c.contains("aac") || m.contains("mp4") || f == "m4a" -> MimeTypes.AUDIO_AAC
            m.contains("mpeg") || f == "mp3" -> MimeTypes.AUDIO_MPEG
            m.contains("wav") || f == "wav" -> MimeTypes.AUDIO_RAW
            else -> candidate.mimeType
        }
    }

    internal fun resolveVideoProbeMime(candidate: VideoStreamCandidate): String {
        val m = candidate.mimeType.lowercase(Locale.ROOT)
        val c = candidate.codec.lowercase(Locale.ROOT)
        val f = candidate.formatName.lowercase(Locale.ROOT)
        return when {
            c.contains("av01") || c.contains("av1") || m.contains("av01") -> MimeTypes.VIDEO_AV1
            c.contains("vp9") || c.contains("vp09") || m.contains("vp9") || m.contains("webm") || f == "webm" -> MimeTypes.VIDEO_VP9
            c.contains("avc") || c.contains("h264") || m.contains("mp4") || f == "mp4" -> MimeTypes.VIDEO_H264
            else -> candidate.mimeType
        }
    }
}

/**
 * Checks actual device hardware/software decoder availability using [MediaCodecList].
 * Never forces unsupported codecs or sample rates.
 */
object AudioCodecCapabilities {
    private val supportedDecoderMimes: Set<String> by lazy {
        runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val mimes = HashSet<String>()
            for (info in codecList.codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    mimes.add(type.lowercase(Locale.ROOT))
                }
            }
            mimes
        }.getOrDefault(emptySet())
    }

    fun isMimeSupported(mimeType: String): Boolean {
        if (mimeType.isBlank()) return true
        val norm = mimeType.lowercase(Locale.ROOT)
        val mimes = supportedDecoderMimes
        // In environments where MediaCodecList is unavailable (e.g., unit tests), assume standard formats work.
        if (mimes.isEmpty()) return true
        return mimes.contains(norm) ||
            (norm == MimeTypes.AUDIO_OPUS && mimes.any { it.contains("opus") }) ||
            (norm == MimeTypes.AUDIO_AAC && mimes.any { it.contains("mp4a") || it.contains("aac") }) ||
            (norm == MimeTypes.AUDIO_VORBIS && mimes.any { it.contains("vorbis") }) ||
            (norm == MimeTypes.AUDIO_FLAC && mimes.any { it.contains("flac") }) ||
            (norm == MimeTypes.AUDIO_MPEG && mimes.any { it.contains("mpeg") }) ||
            (norm == MimeTypes.AUDIO_RAW && mimes.any { it.contains("raw") }) ||
            (norm == MimeTypes.VIDEO_H264 && mimes.any { it.contains("avc") }) ||
            (norm == MimeTypes.VIDEO_VP9 && mimes.any { it.contains("vp9") || it.contains("vp09") }) ||
            (norm == MimeTypes.VIDEO_AV1 && mimes.any { it.contains("av01") })
    }
}
