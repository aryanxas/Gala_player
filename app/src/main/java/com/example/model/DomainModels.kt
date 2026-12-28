package com.example.model

import java.security.MessageDigest
import java.util.Locale

enum class AtmosphereMode(val displayName: String, val subtitle: String) {
    VELVET("Obsidian Cyan", "Deep obsidian surfaces with solid electric cyan"),
    OLED_NEON("OLED Neon", "True #000000 black with glowing cyan visualizers"),
    MATTE_CHARCOAL("Matte Obsidian", "Warm slate charcoal with soft ice-cyan accents")
}

enum class VisualizerStyle(val displayName: String) {
    SHARINGAN("Sharingan"),
    MADARA("Madara Morph"),
    HALO("Radial Halo"),
    NEON_MATRIX("Neon Matrix"),
    BARS("Spectrum Bars"),
    WAVE("Mirror Wave"),
    HORIZON("Beat Horizon")
}

fun VisualizerStyle.isEyePreset(): Boolean =
    this == VisualizerStyle.SHARINGAN ||
        this == VisualizerStyle.MADARA

data class VisualizerSettings(
    val sensitivity: Float = 1.25f,
    val bounce: Float = 1.15f,
    val damping: Float = 0.62f,
    val glow: Float = 1.0f
)

enum class MoodTag(val displayName: String) {
    UNANALYZED("Unanalyzed"),
    CALM("Calm"),
    CHILL("Chill"),
    FOCUSED("Focused"),
    WARM("Warm"),
    ENERGETIC("Energetic"),
    INTENSE("Intense");

    companion object {
        fun fromName(value: String?): MoodTag =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNANALYZED
    }
}

enum class AnalysisStatus {
    PENDING,
    ANALYZING,
    DONE,
    MANUAL,
    FAILED
}

enum class LyricsSource {
    SIDECAR,
    EMBEDDED,
    IMPORTED,
    MANUAL,
    ONLINE,
    ONLINE_LRCLIB,
    ONLINE_YTMUSIC,
    ONLINE_LYRICSOVH
}

enum class SortOption(val displayName: String) {
    BPM_ASC("BPM Low → High"),
    BPM_DESC("BPM High → Low"),
    ENERGY_DESC("Energy High → Low"),
    TITLE("Title A → Z"),
    ARTIST("Artist A → Z"),
    DATE_ADDED("Recently Added"),
    DURATION("Duration"),
    FORMAT("Audio Format")
}

enum class RepeatModeState {
    OFF,
    ALL,
    ONE
}

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class SmartPlaylistRule(
    val minBpm: Int = 60,
    val maxBpm: Int = 200,
    val minEnergy: Float = 0f,
    val maxEnergy: Float = 1f,
    val moods: Set<MoodTag> = emptySet(),
    val formatFilter: String = ""
)

data class AudioAnalysisResult(
    val bpm: Int,
    val energy: Float,
    val mood: MoodTag,
    val spectralBrightness: Float
)

data class PlaybackSnapshot(
    val currentTrackFingerprint: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val queueFingerprints: List<String> = emptyList(),
    val queueIndex: Int = -1,
    val audioSessionId: Int = 0,
    val sleepTimerEndMs: Long? = null,
    val playbackError: String? = null
)

data class VisualizerFrame(
    val bands: FloatArray = FloatArray(32),
    val bands64: FloatArray = FloatArray(64),
    val peakHold64: FloatArray = FloatArray(64),
    val waveform: FloatArray = FloatArray(128),
    val bassEnergy: Float = 0f,
    val trebleEnergy: Float = 0f,
    val rmsEnergy: Float = 0f,
    val beatPulse: Float = 0f,
    val isLivePcm: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VisualizerFrame) return false
        return bassEnergy == other.bassEnergy &&
            trebleEnergy == other.trebleEnergy &&
            rmsEnergy == other.rmsEnergy &&
            beatPulse == other.beatPulse &&
            isLivePcm == other.isLivePcm &&
            bands.contentEquals(other.bands) &&
            bands64.contentEquals(other.bands64) &&
            peakHold64.contentEquals(other.peakHold64) &&
            waveform.contentEquals(other.waveform)
    }

    override fun hashCode(): Int {
        var result = bands.contentHashCode()
        result = 31 * result + bands64.contentHashCode()
        result = 31 * result + peakHold64.contentHashCode()
        result = 31 * result + waveform.contentHashCode()
        result = 31 * result + bassEnergy.hashCode()
        result = 31 * result + trebleEnergy.hashCode()
        result = 31 * result + rmsEnergy.hashCode()
        result = 31 * result + beatPulse.hashCode()
        result = 31 * result + isLivePcm.hashCode()
        return result
    }
}

object TrackUtils {
    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatOffset(ms: Long): String {
        val seconds = ms / 1000.0
        return String.format(Locale.US, "%+.1fs", seconds)
    }

    fun buildFingerprint(title: String, artist: String, durationMs: Long, displayName: String): String {
        val normalized = listOf(
            title.trim().lowercase(Locale.ROOT),
            artist.trim().lowercase(Locale.ROOT),
            (durationMs / 1000L).toString(),
            displayName.trim().lowercase(Locale.ROOT)
        ).joinToString("|")
        val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.take(16).joinToString("") { "%02x".format(it) }
    }

    fun extractFormatBadge(mimeType: String?, fileName: String?): String {
        val ext = fileName?.substringAfterLast('.', "")?.uppercase(Locale.ROOT).orEmpty()
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime.contains("flac") || ext == "FLAC" -> "FLAC"
            mime.contains("opus") || ext == "OPUS" -> "OPUS"
            mime.contains("vorbis") || mime.contains("ogg") || ext == "OGG" -> "OGG"
            mime.contains("alac") || ext == "ALAC" -> "ALAC"
            mime.contains("wav") || mime.contains("x-wav") || ext == "WAV" -> "WAV"
            mime.contains("aiff") || ext == "AIFF" || ext == "AIF" -> "AIFF"
            mime.contains("mp4") || mime.contains("m4a") || ext == "M4A" -> "M4A"
            mime.contains("aac") || ext == "AAC" -> "AAC"
            mime.contains("webm") || ext == "WEBM" || ext == "WEBA" -> "WEBA"
            mime.contains("amr") || ext == "AMR" -> "AMR"
            mime.contains("midi") || ext == "MID" || ext == "MIDI" -> "MIDI"
            mime.contains("mpeg") || ext == "MP3" -> "MP3"
            ext.isNotBlank() && ext.length <= 5 -> ext
            else -> "AUDIO"
        }
    }

    fun formatSampleRate(sampleRateHz: Int): String =
        if (sampleRateHz <= 0) "—" else String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)

    fun formatBitrate(bitrateBps: Int): String =
        if (bitrateBps <= 0) "—" else "${bitrateBps / 1000} kbps"

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
        else "${bytes / 1024L} KB"
    }
}
