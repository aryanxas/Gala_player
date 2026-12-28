package com.example.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastDownloadEngineTest {

    @Test
    fun splitIntoChunksHandlesZeroTinyEvenAndOddSizes() {
        assertTrue(FastDownloadEngine.splitIntoChunks(0L, 8).isEmpty())
        assertTrue(FastDownloadEngine.splitIntoChunks(-100L, 8).isEmpty())

        // Tiny file should stay a single chunk to avoid over-fragmenting
        val tiny = FastDownloadEngine.splitIntoChunks(5_000L, 8)
        assertEquals(1, tiny.size)
        assertEquals(0L, tiny.first().startOffset)
        assertEquals(4_999L, tiny.first().endOffset)
        assertEquals(5_000L, tiny.first().length)

        // Exact 1 MB with 8 threads -> 8 x 128 KB chunks
        val oneMb = 1024L * 1024L
        val even = FastDownloadEngine.splitIntoChunks(oneMb, 8)
        assertEquals(8, even.size)
        assertEquals(oneMb, even.sumOf { it.length })

        // Odd size with high thread count (>16 clamped to 16)
        val oddTotal = 10L * 1024L * 1024L + 3L
        val odd = FastDownloadEngine.splitIntoChunks(oddTotal, 64)
        assertEquals(16, odd.size)
        var expectedStart = 0L
        for ((idx, c) in odd.withIndex()) {
            assertEquals(idx, c.index)
            assertEquals(expectedStart, c.startOffset)
            assertTrue(c.endOffset >= c.startOffset)
            assertEquals(c.length, c.endOffset - c.startOffset + 1L)
            expectedStart = c.endOffset + 1L
        }
        assertEquals(oddTotal, expectedStart)

        // Thread count < 1 clamped to 1
        val single = FastDownloadEngine.splitIntoChunks(oneMb, 0)
        assertEquals(1, single.size)
        assertEquals(oneMb, single.first().length)
    }

    @Test
    fun sanitizeFileNameRemovesTraversalAndIllegalCharsAndPreservesExt() {
        assertEquals("passwd", FastDownloadEngine.sanitizeFileName("../../etc/passwd"))
        assertEquals("a_b_c_.mp4", FastDownloadEngine.sanitizeFileName("a:b*c?.mp4"))
        assertEquals("download", FastDownloadEngine.sanitizeFileName("   ...  "))
        assertEquals("fallback.bin", FastDownloadEngine.sanitizeFileName("", fallback = "fallback.bin"))

        val longName = "x".repeat(250) + ".mp4"
        val truncated = FastDownloadEngine.sanitizeFileName(longName)
        assertTrue(truncated.length <= 180)
        assertTrue(truncated.endsWith(".mp4"))
    }

    @Test
    fun guessFileNamePrefersContentDispositionThenUrlThenMime() {
        assertEquals(
            "my song.mp3",
            FastDownloadEngine.guessFileName(
                url = "https://example.com/stream?id=1",
                contentDisposition = "attachment; filename*=UTF-8''my%20song.mp3",
                mimeType = "audio/mpeg"
            )
        )
        assertEquals(
            "report.pdf",
            FastDownloadEngine.guessFileName(
                url = "https://example.com/dl",
                contentDisposition = "attachment; filename=\"report.pdf\"",
                mimeType = "application/pdf"
            )
        )
        assertEquals(
            "clip.mkv",
            FastDownloadEngine.guessFileName(
                url = "https://cdn.example.com/videos/clip.mkv?token=abc",
                contentDisposition = null,
                mimeType = "video/x-matroska"
            )
        )
        assertEquals(
            "episode.mp4",
            FastDownloadEngine.guessFileName(
                url = "https://cdn.example.com/episode",
                contentDisposition = null,
                mimeType = "video/mp4; charset=binary"
            )
        )
    }

    @Test
    fun computeSpeedEtaAndFormatEtaBehaveProperly() {
        val (speed1, eta1) = FastDownloadEngine.computeSpeedEta(
            bytesDelta = 500_000L,
            elapsedMs = 1_000L,
            previousSpeedBps = 0L,
            remainingBytes = 1_000_000L
        )
        assertEquals(500_000L, speed1)
        assertEquals(2L, eta1)

        // EMA smoothing blends previous and new speed
        val (speed2, eta2) = FastDownloadEngine.computeSpeedEta(
            bytesDelta = 1_000_000L,
            elapsedMs = 1_000L,
            previousSpeedBps = speed1,
            remainingBytes = 1_350_000L
        )
        assertEquals((1_000_000.0 * 0.35 + 500_000.0 * 0.65).toLong(), speed2)
        assertTrue(eta2 in 2L..3L)

        // Unknown remaining bytes -> -1 ETA
        val (_, unknownEta) = FastDownloadEngine.computeSpeedEta(
            bytesDelta = 100_000L,
            elapsedMs = 500L,
            previousSpeedBps = 0L,
            remainingBytes = -1L
        )
        assertEquals(-1L, unknownEta)

        assertEquals("--", FastDownloadEngine.formatEta(-1L))
        assertEquals("45s", FastDownloadEngine.formatEta(45L))
        assertEquals("2m 5s", FastDownloadEngine.formatEta(125L))
        assertEquals("1h 1m", FastDownloadEngine.formatEta(3_665L))
    }

    @Test
    fun urlValidationRangeParsingStatusMappingAndRetryCodes() {
        assertTrue(FastDownloadEngine.isValidHttpUrl("https://example.com/file.mp4"))
        assertTrue(FastDownloadEngine.isValidHttpUrl("http://example.com/file.mp4"))
        assertFalse(FastDownloadEngine.isValidHttpUrl("file:///etc/passwd"))
        assertFalse(FastDownloadEngine.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(FastDownloadEngine.isValidHttpUrl("data:text/plain;base64,SGVsbG8="))
        assertFalse(FastDownloadEngine.isValidHttpUrl("not a url"))

        assertEquals(123_456L, FastDownloadEngine.parseContentRangeTotal("bytes 0-0/123456"))
        assertEquals(999L, FastDownloadEngine.parseContentRangeTotal("bytes 10-20/999"))
        assertEquals(-1L, FastDownloadEngine.parseContentRangeTotal("bytes 0-0/*"))
        assertEquals(-1L, FastDownloadEngine.parseContentRangeTotal(null))

        assertEquals("PENDING", FastDownloadEngine.toDbStatus(FastDownloadEngine.STATUS_QUEUED))
        assertEquals("RUNNING", FastDownloadEngine.toDbStatus(FastDownloadEngine.STATUS_RUNNING))
        assertEquals("PAUSED", FastDownloadEngine.toDbStatus(FastDownloadEngine.STATUS_PAUSED))
        assertEquals("COMPLETED", FastDownloadEngine.toDbStatus(FastDownloadEngine.STATUS_COMPLETED))
        assertEquals("FAILED", FastDownloadEngine.toDbStatus(FastDownloadEngine.STATUS_FAILED))
        assertEquals("CANCELLED", FastDownloadEngine.toDbStatus(FastDownloadEngine.STATUS_CANCELLED))

        assertTrue(FastDownloadEngine.isRetryableHttpCode(429))
        assertTrue(FastDownloadEngine.isRetryableHttpCode(503))
        assertFalse(FastDownloadEngine.isRetryableHttpCode(404))
        assertFalse(FastDownloadEngine.isRetryableHttpCode(403))
    }

    @Test
    fun atomicSingleStreamFallbackNeverRevertsToParallelChunks() {
        val chunks = FastDownloadEngine.splitIntoChunks(2L * 1024L * 1024L, 4)
        val initial = FastDownloadEngine.DownloadSidecar(
            dbId = 42L,
            url = "https://example.com/big.mp4",
            fileName = "big.mp4",
            mimeType = "video/mp4",
            subfolder = "Gala Player",
            userAgent = null,
            referer = null,
            cookies = null,
            totalBytes = 2L * 1024L * 1024L,
            acceptRanges = true,
            threadCount = chunks.size,
            partPath = "/tmp/big.part",
            chunks = chunks
        )
        val ref = java.util.concurrent.atomic.AtomicReference(initial)
        val afterFallback = ref.updateAndGet { cur ->
            FastDownloadEngine.transitionToSingleStreamFallback(cur)
        }
        assertFalse(afterFallback.acceptRanges)
        assertEquals(1, afterFallback.threadCount)
        assertTrue(afterFallback.chunks.isEmpty())

        // Simulate progressJob attempting to persist chunk progress after fallback occurred.
        val afterProgressTick = ref.updateAndGet { cur ->
            if (cur.acceptRanges && cur.chunks.isNotEmpty()) {
                cur.copy(chunks = cur.chunks.map { it.copy(downloaded = 123L) })
            } else {
                cur
            }
        }
        assertFalse(afterProgressTick.acceptRanges)
        assertEquals(1, afterProgressTick.threadCount)
        assertTrue(afterProgressTick.chunks.isEmpty())
    }
}
