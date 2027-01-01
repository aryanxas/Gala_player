package com.example.video

import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalVideoItem(
    val id: Long,
    val contentUri: Uri,
    val fileName: String,       // Full filename WITH extension (e.g. Screenrecording_20261101_173334_com.pubg.imobile.mp4)
    val folderPath: String,     // Parent directory absolute path
    val folderName: String,     // Parent directory display name
    val fullPath: String,       // Absolute file path when available
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val isHiddenFile: Boolean = false
) {
    val stableKey: String get() = fullPath.ifBlank { contentUri.toString() }
    val displayResolution: String
        get() = when {
            height >= 2160 || width >= 3840 -> "4K"
            height >= 1440 || width >= 2560 -> "1440p"
            height >= 1080 || width >= 1920 -> "1080p"
            height >= 720 || width >= 1280 -> "720p"
            height >= 480 -> "480p"
            height > 0 && width > 0 -> "${width}×${height}"
            else -> ""
        }
}

data class VideoFolder(
    val folderPath: String,
    val name: String,
    val videos: List<LocalVideoItem>,
    val totalSizeBytes: Long,
    val latestDateSec: Long
) {
    val videoCount: Int get() = videos.size
    val displayCountLabel: String get() = if (videoCount == 1) "1 video" else "$videoCount videos"
}

data class VideoPlaylist(
    val id: String,
    val name: String,
    val videoKeys: List<String>
)

enum class VideoResumeMode(val label: String) {
    ASK("Ask every time"),
    RESUME("Always resume"),
    RESTART("Start over")
}

enum class VideoOrientationMode(val label: String) {
    AUTO("System default"),
    LANDSCAPE("Landscape"),
    PORTRAIT("Portrait")
}

enum class VideoAspectMode(val label: String) {
    FIT("Fit"),
    ZOOM("Fill / Crop"),
    FILL("Stretch")
}

enum class VideoSortField(val label: String) {
    NAME("Name"),
    DATE("Date added"),
    SIZE("Size"),
    DURATION("Duration"),
    COUNT("Video count")
}

enum class VideoFilterScope(val label: String) {
    ALL_FOLDERS("All folders"),
    ALL_VIDEOS("All videos"),
    HIDDEN("Hidden folders")
}

enum class SubtitleSize(val label: String, val fontSp: Float, val lineHeightSp: Float) {
    SMALL("Small", 13f, 18f),
    MEDIUM("Medium", 15f, 21f),
    LARGE("Large", 18f, 25f),
    EXTRA_LARGE("XL", 22f, 30f);

    companion object {
        fun fromName(raw: String?): SubtitleSize =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class SubtitleColorPreset(val label: String, val argb: Long) {
    WHITE("White", 0xFFFFFFFFL),
    YELLOW("Yellow", 0xFFFFE066L),
    CYAN("Cyan", 0xFF67E8F9L),
    GREEN("Green", 0xFF86EFACL);

    companion object {
        fun fromName(raw: String?): SubtitleColorPreset =
            entries.firstOrNull { it.name == raw } ?: WHITE
    }
}

enum class SubtitleBgMode(val label: String, val alpha: Float) {
    NONE("None", 0f),
    SOFT("Soft", 0.56f),
    DARK("Dark", 0.84f);

    companion object {
        fun fromName(raw: String?): SubtitleBgMode =
            entries.firstOrNull { it.name == raw } ?: SOFT
    }
}

enum class SubtitlePosition(val label: String) {
    BOTTOM("Bottom"),
    MID_LOWER("Lower-Mid"),
    TOP("Top");

    companion object {
        fun fromName(raw: String?): SubtitlePosition =
            entries.firstOrNull { it.name == raw } ?: BOTTOM
    }
}

enum class SubtitlePositionMode {
    PRESET,
    CUSTOM_DRAGGED;

    companion object {
        fun fromName(raw: String?): SubtitlePositionMode =
            entries.firstOrNull { it.name == raw } ?: PRESET
    }
}

data class VideoSubtitleStyle(
    val size: SubtitleSize = SubtitleSize.MEDIUM,
    val color: SubtitleColorPreset = SubtitleColorPreset.WHITE,
    val background: SubtitleBgMode = SubtitleBgMode.SOFT,
    val position: SubtitlePosition = SubtitlePosition.BOTTOM,
    val positionMode: SubtitlePositionMode = SubtitlePositionMode.PRESET,
    val customX: Float = DEFAULT_CUSTOM_X,
    val customY: Float = DEFAULT_CUSTOM_Y
) {
    companion object {
        const val DEFAULT_CUSTOM_X = 0.5f
        const val DEFAULT_CUSTOM_Y = 0.86f
    }
}

/**
 * Pure-Kotlin coordinate clamping and normalization helpers for free-form subtitle positioning.
 */
object SubtitlePositionPolicy {
    fun clampTopLeftPx(
        rawX: Float,
        rawY: Float,
        containerW: Float,
        containerH: Float,
        subtitleW: Float,
        subtitleH: Float,
        padPx: Float,
        topBarPx: Float,
        bottomBarPx: Float
    ): Pair<Float, Float> {
        val safeContainerW = containerW.coerceAtLeast(1f)
        val safeContainerH = containerH.coerceAtLeast(1f)
        val minX = padPx.coerceAtLeast(0f)
        val maxX = (safeContainerW - subtitleW - padPx).coerceAtLeast(minX)
        val minY = (topBarPx + padPx).coerceAtLeast(0f)
        val maxY = (safeContainerH - bottomBarPx - subtitleH - padPx).coerceAtLeast(minY)
        return rawX.coerceIn(minX, maxX) to rawY.coerceIn(minY, maxY)
    }

    fun normalizedFromTopLeft(
        leftPx: Float,
        topPx: Float,
        containerW: Float,
        containerH: Float,
        subtitleW: Float,
        subtitleH: Float
    ): Pair<Float, Float> {
        val safeW = containerW.coerceAtLeast(1f)
        val safeH = containerH.coerceAtLeast(1f)
        val centerX = (leftPx + subtitleW / 2f) / safeW
        val centerY = (topPx + subtitleH / 2f) / safeH
        return centerX.coerceIn(0f, 1f) to centerY.coerceIn(0f, 1f)
    }

    fun topLeftFromNormalized(
        normX: Float,
        normY: Float,
        containerW: Float,
        containerH: Float,
        subtitleW: Float,
        subtitleH: Float,
        padPx: Float,
        topBarPx: Float,
        bottomBarPx: Float
    ): Pair<Float, Float> {
        val rawLeft = normX.coerceIn(0f, 1f) * containerW - subtitleW / 2f
        val rawTop = normY.coerceIn(0f, 1f) * containerH - subtitleH / 2f
        return clampTopLeftPx(
            rawX = rawLeft,
            rawY = rawTop,
            containerW = containerW,
            containerH = containerH,
            subtitleW = subtitleW,
            subtitleH = subtitleH,
            padPx = padPx,
            topBarPx = topBarPx,
            bottomBarPx = bottomBarPx
        )
    }
}

data class VideoTrackMemory(
    val audioTrackId: String? = null,
    val audioLanguage: String? = null,
    val subtitleTrackId: String? = null,
    val subtitleLanguage: String? = null,
    val subtitlesEnabled: Boolean? = null,
    val externalSubtitleUri: String? = null,
    val externalSubtitleName: String? = null,
    val subtitleOffsetMs: Long = 0L
)

data class VideoPlayerSettings(
    val showNomediaFiles: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val resumeMode: VideoResumeMode = VideoResumeMode.ASK,
    val rememberBrightness: Boolean = true,
    val savedBrightness: Float = -1f, // -1f = system
    val rememberBackgroundPlay: Boolean = false,
    val rememberAspectRatio: Boolean = true,
    val savedAspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val rememberSpeed: Boolean = false,
    val savedSpeed: Float = 1.0f,
    val defaultOrientation: VideoOrientationMode = VideoOrientationMode.LANDSCAPE,
    val seekStepSeconds: Int = 10,
    val autoplayNext: Boolean = true,
    val autoPip: Boolean = false,
    val showRemainingTime: Boolean = true,
    val showClock: Boolean = true,
    val showBattery: Boolean = true,
    val gestureControl: Boolean = true,
    val preferredAudioLanguage: String = "System default",
    val showSubtitles: Boolean = true,
    val preferredSubtitleLanguage: String = "No language preference",
    val showRecentlyPlayed: Boolean = true,
    val showFloatingPlayButton: Boolean = true,
    val isGridLayout: Boolean = false,
    val sortField: VideoSortField = VideoSortField.NAME,
    val sortAscending: Boolean = true,
    val subtitleStyle: VideoSubtitleStyle = VideoSubtitleStyle(),
    val vaultAutoLockMode: VaultAutoLockMode = VaultAutoLockMode.IMMEDIATE
)

object VideoFormatUtils {
    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatFullDate(epochSec: Long): String {
        if (epochSec <= 0L) return "Unknown"
        return runCatching {
            val sdf = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.US)
            sdf.format(Date(epochSec * 1000L))
        }.getOrDefault("Unknown")
    }

    fun formatShortDate(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        return runCatching {
            val sdf = SimpleDateFormat("MMM d, yyyy", Locale.US)
            sdf.format(Date(epochSec * 1000L))
        }.getOrDefault("")
    }
}
