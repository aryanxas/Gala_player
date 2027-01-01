package com.example

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.share.ShareMediaRepository
import com.example.ui.components.RichTextFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloaderAndRichTextTest {

    @Test
    fun chooseChunkCount_scalesByFileSize() {
        assertEquals(1, ShareMediaRepository.chooseChunkCount(0L))
        assertEquals(1, ShareMediaRepository.chooseChunkCount(512L * 1024L))
        assertEquals(6, ShareMediaRepository.chooseChunkCount(1L * 1024L * 1024L))
        assertEquals(6, ShareMediaRepository.chooseChunkCount(10L * 1024L * 1024L))
        assertEquals(8, ShareMediaRepository.chooseChunkCount(15L * 1024L * 1024L))
        assertEquals(8, ShareMediaRepository.chooseChunkCount(250L * 1024L * 1024L))
    }

    @Test
    fun downloaderConstants_matchHighSpeedRequirements() {
        assertEquals(65536, ShareMediaRepository.IO_BUFFER_BYTES)
        assertEquals(3, ShareMediaRepository.MAX_CHUNK_RETRIES)
    }

    @Test
    fun buildByteRanges_handlesZeroAndSmallFiles() {
        assertTrue(ShareMediaRepository.buildByteRanges(0L, 6).isEmpty())
        assertTrue(ShareMediaRepository.buildByteRanges(-10L, 6).isEmpty())

        val tiny = ShareMediaRepository.buildByteRanges(3L, 8)
        assertEquals(3, tiny.size)
        assertEquals(0L, tiny[0].start)
        assertEquals(0L, tiny[0].end)
        assertEquals(1L, tiny[1].start)
        assertEquals(1L, tiny[1].end)
        assertEquals(2L, tiny[2].start)
        assertEquals(2L, tiny[2].end)
    }

    @Test
    fun buildByteRanges_areContiguousWithoutGapsOrOverlaps() {
        val sizes = listOf(1_048_577L, 12_345_678L, 100_000_003L, 5L * 1024L * 1024L * 1024L + 7L)
        for (total in sizes) {
            val chunks = ShareMediaRepository.chooseChunkCount(total)
            val ranges = ShareMediaRepository.buildByteRanges(total, chunks)
            assertEquals(chunks, ranges.size)
            assertEquals(0L, ranges.first().start)
            assertEquals(total - 1L, ranges.last().end)

            var expectedStart = 0L
            var sum = 0L
            for (r in ranges) {
                assertEquals(expectedStart, r.start)
                assertTrue(r.end >= r.start)
                sum += r.length
                expectedStart = r.end + 1L
            }
            assertEquals(total, sum)
        }
    }

    @Test
    fun richTextFormatter_parsesMarkdownBoldAndStripsMarkers() {
        val parsed = RichTextFormatter.parse("Hello **World** and __Gala__")
        assertEquals("Hello World and Gala", parsed.text)
        assertFalse(parsed.text.contains("**"))
        assertFalse(parsed.text.contains("__"))

        val worldStart = parsed.text.indexOf("World")
        val galaStart = parsed.text.indexOf("Gala")
        assertTrue(parsed.spanStyles.any { it.start <= worldStart && it.end >= worldStart + 5 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(parsed.spanStyles.any { it.start <= galaStart && it.end >= galaStart + 4 && it.item.fontWeight == FontWeight.Bold })
    }

    @Test
    fun richTextFormatter_parsesHtmlTagsAndEntities() {
        val parsed = RichTextFormatter.parse("<b>Fast</b> &amp; <strong>Smooth</strong><br/><em>HD</em>")
        assertEquals("Fast & Smooth\nHD", parsed.text)
        assertFalse(parsed.text.contains("<"))
        assertFalse(parsed.text.contains(">"))

        val fastStart = parsed.text.indexOf("Fast")
        val smoothStart = parsed.text.indexOf("Smooth")
        val hdStart = parsed.text.indexOf("HD")
        assertTrue(parsed.spanStyles.any { it.start <= fastStart && it.end >= fastStart + 4 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(parsed.spanStyles.any { it.start <= smoothStart && it.end >= smoothStart + 6 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(parsed.spanStyles.any { it.start <= hdStart && it.end >= hdStart + 2 && it.item.fontStyle == FontStyle.Italic })
    }

    @Test
    fun richTextFormatter_handlesHtmlHeadingsAndMarkdownHeadingsAndUnmatchedMarkers() {
        val mdHeading = RichTextFormatter.parse("### Release Notes\n- **Faster** downloads")
        assertEquals("Release Notes\n• Faster downloads", mdHeading.text)
        assertTrue(mdHeading.spanStyles.any { it.start == 0 && it.end == "Release Notes".length && it.item.fontWeight == FontWeight.Bold })

        val htmlHeading = RichTextFormatter.parse("<h2>Update</h2>Body")
        assertEquals("Update\nBody", htmlHeading.text)
        assertTrue(htmlHeading.spanStyles.any { it.start == 0 && it.end == "Update".length && it.item.fontWeight == FontWeight.Bold })

        val dangling = RichTextFormatter.toPlainText("Dangling **bold marker")
        assertEquals("Dangling bold marker", dangling)
        assertFalse(dangling.contains("**"))
    }
}
