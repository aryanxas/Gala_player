package com.example.playback

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreamQualityPolicyTest {

    @Test
    fun selectsMaximumCompatibleAudioIndependentlyOf720pVideo() {
        val videoCandidates = listOf(
            VideoStreamCandidate("https://example.com/v1080.mp4", "video/mp4", "MP4", "avc1.640028", 1920, 1080, 30, 4_000_000, isVideoOnly = true),
            VideoStreamCandidate("https://example.com/v720.mp4", "video/mp4", "MP4", "avc1.4d401f", 1280, 720, 30, 2_000_000, isVideoOnly = true),
            VideoStreamCandidate("https://example.com/v480.mp4", "video/mp4", "MP4", "avc1.4d401f", 854, 480, 30, 1_000_000, isVideoOnly = true)
        )
        val audioCandidates = listOf(
            AudioStreamCandidate("https://example.com/a48.m4a", "audio/mp4", "M4A", "mp4a.40.5", bitrateKbps = 48, sampleRateHz = 44100, channelCount = 2),
            AudioStreamCandidate("https://example.com/a128.m4a", "audio/mp4", "M4A", "mp4a.40.2", bitrateKbps = 128, sampleRateHz = 44100, channelCount = 2),
            AudioStreamCandidate("https://example.com/a160_drc.webm", "audio/webm", "OPUS", "opus", bitrateKbps = 160, sampleRateHz = 48000, channelCount = 2, isDrc = true),
            AudioStreamCandidate("https://example.com/a160.webm", "audio/webm", "OPUS", "opus", bitrateKbps = 160, sampleRateHz = 48000, channelCount = 2, isDrc = false)
        )

        val pickedVideo = StreamQualitySelectionPolicy.selectBestVideo(videoCandidates, VideoQualityPreference.P720_HD)
        val pickedAudio = StreamQualitySelectionPolicy.selectBestAudio(audioCandidates, AudioQualityPreference.HIGHEST_AVAILABLE)

        assertNotNull(pickedVideo)
        assertNotNull(pickedAudio)
        assertEquals(720, pickedVideo!!.height)
        assertEquals(1280, pickedVideo.width)
        // Highest bitrate, non-DRC Opus selected independently of 720p video cap
        assertEquals("https://example.com/a160.webm", pickedAudio!!.url)
        assertEquals(160, pickedAudio.effectiveBitrateKbps)
        assertEquals(48000, pickedAudio.sampleRateHz)
        assertFalse("Opus must never be marked lossless", pickedAudio.isLossless)
    }

    @Test
    fun respectsDeviceCodecCompatibilityAndBitrateOverCodecName() {
        val candidates = listOf(
            AudioStreamCandidate("https://example.com/opus160.webm", "audio/webm", "OPUS", "opus", bitrateKbps = 160),
            AudioStreamCandidate("https://example.com/aac256.m4a", "audio/mp4", "M4A", "mp4a.40.2", bitrateKbps = 256),
            AudioStreamCandidate("https://example.com/aac128.m4a", "audio/mp4", "M4A", "mp4a.40.2", bitrateKbps = 128)
        )

        // When all are supported, higher bitrate AAC 256 wins over Opus 160
        val highest = StreamQualitySelectionPolicy.selectBestAudio(
            candidates = candidates,
            preference = AudioQualityPreference.HIGHEST_AVAILABLE,
            isMimeSupported = { true }
        )
        assertEquals("https://example.com/aac256.m4a", highest?.url)

        // When AAC isn't supported, falls back to compatible Opus 160
        val compatFallback = StreamQualitySelectionPolicy.selectBestAudio(
            candidates = candidates,
            preference = AudioQualityPreference.HIGHEST_AVAILABLE,
            isMimeSupported = { it.contains("opus", ignoreCase = true) }
        )
        assertEquals("https://example.com/opus160.webm", compatFallback?.url)
    }

    @Test
    fun dataSaverSelectsEfficientStreamWithinCap() {
        val candidates = listOf(
            AudioStreamCandidate("https://example.com/opus160.webm", "audio/webm", "OPUS", "opus", bitrateKbps = 160),
            AudioStreamCandidate("https://example.com/opus64.webm", "audio/webm", "OPUS", "opus", bitrateKbps = 64),
            AudioStreamCandidate("https://example.com/mp3_48.mp3", "audio/mpeg", "MP3", "mp3", bitrateKbps = 48)
        )

        val picked = StreamQualitySelectionPolicy.selectBestAudio(candidates, AudioQualityPreference.DATA_SAVER)
        assertEquals("https://example.com/opus64.webm", picked?.url)
    }

    @Test
    fun losslessDetectionIsHonest() {
        assertTrue(StreamQualitySelectionPolicy.isLosslessFormat("audio/flac", "FLAC", "flac"))
        assertTrue(StreamQualitySelectionPolicy.isLosslessFormat("audio/wav", "WAV", "pcm"))
        assertTrue(StreamQualitySelectionPolicy.isLosslessFormat("audio/mp4", "M4A", "alac"))
        assertFalse(StreamQualitySelectionPolicy.isLosslessFormat("audio/webm", "OPUS", "opus"))
        assertFalse(StreamQualitySelectionPolicy.isLosslessFormat("audio/mp4", "M4A", "mp4a.40.2"))
        assertFalse(StreamQualitySelectionPolicy.isLosslessFormat("audio/mpeg", "MP3", "mp3"))
    }

    @Test
    fun videoFallsBackToLowerResAndNeverLabelsLowerResAsHd() {
        val onlyLower = listOf(
            VideoStreamCandidate("https://example.com/v480.mp4", "video/mp4", "MP4", "avc1", 854, 480, 30, 900_000),
            VideoStreamCandidate("https://example.com/v360.mp4", "video/mp4", "MP4", "avc1", 640, 360, 30, 500_000)
        )

        val picked = StreamQualitySelectionPolicy.selectBestVideo(onlyLower, VideoQualityPreference.P720_HD)
        assertEquals(480, picked?.height)
        assertFalse(StreamQualitySelectionPolicy.isTrueHd(854, 480))
        assertFalse(StreamQualitySelectionPolicy.isTrueHd(640, 360))
        assertTrue(StreamQualitySelectionPolicy.isTrueHd(1280, 720))

        val info480 = ActivePlaybackQualityInfo(hasVideo = true, videoWidth = 854, videoHeight = 480)
        assertFalse("480p must never be labeled HD", info480.videoResolutionLabel.contains("HD"))
        assertEquals("854 × 480 (480p)", info480.videoResolutionLabel)
        assertEquals("—", info480.audioBitrateLabel)
        assertEquals("—", info480.sampleRateLabel)
        assertEquals("—", info480.channelConfigLabel)

        val info720 = ActivePlaybackQualityInfo(hasVideo = true, videoWidth = 1280, videoHeight = 720)
        assertEquals("1280 × 720 (HD)", info720.videoResolutionLabel)

        val infoIframe = ActivePlaybackQualityInfo(hasVideo = true, isYouTubeIframe = true)
        assertEquals("Managed by YT Music", infoIframe.videoResolutionLabel)
        assertEquals("Managed by YT Music", infoIframe.audioCodecLabel)
    }

    @Test
    fun videoAndAudioQualityPreferencesPersistIndependentlyInDataStore() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = AppPreferencesRepository(context)

        // Check defaults: Video = 720p HD, Audio = Highest Available
        val defaults = repo.preferences.first()
        assertEquals(VideoQualityPreference.P720_HD, defaults.videoQualityPreference)
        assertEquals(AudioQualityPreference.HIGHEST_AVAILABLE, defaults.audioQualityPreference)

        // Changing video must not alter audio
        repo.setVideoQualityPreference(VideoQualityPreference.P480)
        val afterVideo = repo.preferences.first()
        assertEquals(VideoQualityPreference.P480, afterVideo.videoQualityPreference)
        assertEquals(AudioQualityPreference.HIGHEST_AVAILABLE, afterVideo.audioQualityPreference)

        // Changing audio must not alter video
        repo.setAudioQualityPreference(AudioQualityPreference.DATA_SAVER)
        val afterAudio = repo.preferences.first()
        assertEquals(VideoQualityPreference.P480, afterAudio.videoQualityPreference)
        assertEquals(AudioQualityPreference.DATA_SAVER, afterAudio.audioQualityPreference)

        // Restore defaults cleanly
        repo.setVideoQualityPreference(VideoQualityPreference.P720_HD)
        repo.setAudioQualityPreference(AudioQualityPreference.HIGHEST_AVAILABLE)
    }
}
