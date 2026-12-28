package com.example.data.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.InputStream
import kotlin.math.min

/**
 * Pure-Kotlin embedded album art extractor for MP3 (ID3v2.2/v2.3/v2.4) and FLAC files.
 * Avoids calling MediaMetadataRetriever.getEmbeddedPicture(), which emits native JNI error logs
 * ("E/MediaMetadataRetrieverJNI: getEmbeddedPicture failed") whenever a track has no cover art.
 */
object EmbeddedArtworkExtractor {
    private const val MAX_TAG_BYTES = 8 * 1024 * 1024 // 8 MB safety cap
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024 // 6 MB safety cap

    fun extractBitmap(context: Context, uri: Uri, maxDimensionPx: Int = 640): Bitmap? {
        val bytes = extractImageBytes(context, uri) ?: return null
        return decodeSampledBitmap(bytes, maxDimensionPx)
    }

    fun extractImageBytes(context: Context, uri: Uri): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = readExactOrLess(stream, 10)
                if (header.size < 4) return@use null
                when {
                    header[0] == 'I'.code.toByte() &&
                        header[1] == 'D'.code.toByte() &&
                        header[2] == '3'.code.toByte() &&
                        header.size == 10 -> parseId3v2Picture(header, stream)
                    header[0] == 'f'.code.toByte() &&
                        header[1] == 'L'.code.toByte() &&
                        header[2] == 'a'.code.toByte() &&
                        header[3] == 'C'.code.toByte() -> {
                        val leftover = if (header.size > 4) header.copyOfRange(4, header.size) else ByteArray(0)
                        parseFlacPicture(leftover, stream)
                    }
                    else -> null
                }
            }
        }.getOrNull()
    }

    private fun parseId3v2Picture(header: ByteArray, stream: InputStream): ByteArray? {
        val majorVersion = header[3].toInt() and 0xFF
        if (majorVersion !in 2..4) return null
        val flags = header[5].toInt() and 0xFF
        val hasExtendedHeader = (flags and 0x40) != 0
        val tagSize = readSynchsafeInt(header, 6)
        if (tagSize <= 0 || tagSize > MAX_TAG_BYTES) return null

        val tagData = readExactOrLess(stream, tagSize)
        var pos = 0

        if (hasExtendedHeader && tagData.size >= 4) {
            val extSize = if (majorVersion == 4) readSynchsafeInt(tagData, 0) else readIntBE(tagData, 0) + 4
            if (extSize in 1..(tagData.size)) {
                pos = extSize
            }
        }

        while (pos < tagData.size) {
            if (majorVersion == 2) {
                if (pos + 6 > tagData.size) break
                val id0 = tagData[pos].toInt() and 0xFF
                if (id0 == 0) break
                val frameId = String(tagData, pos, 3, Charsets.ISO_8859_1)
                val frameSize = ((tagData[pos + 3].toInt() and 0xFF) shl 16) or
                    ((tagData[pos + 4].toInt() and 0xFF) shl 8) or
                    (tagData[pos + 5].toInt() and 0xFF)
                val bodyStart = pos + 6
                if (frameSize <= 0 || bodyStart + frameSize > tagData.size) break
                if (frameId == "PIC") {
                    extractFromPicV22(tagData, bodyStart, frameSize)?.let { return it }
                }
                pos = bodyStart + frameSize
            } else {
                if (pos + 10 > tagData.size) break
                val id0 = tagData[pos].toInt() and 0xFF
                if (id0 == 0) break
                val frameId = String(tagData, pos, 4, Charsets.ISO_8859_1)
                val frameSize = if (majorVersion == 4) {
                    readSynchsafeInt(tagData, pos + 4)
                } else {
                    readIntBE(tagData, pos + 4)
                }
                val bodyStart = pos + 10
                if (frameSize <= 0 || bodyStart + frameSize > tagData.size) break
                if (frameId == "APIC") {
                    val frameFlags = ((tagData[pos + 8].toInt() and 0xFF) shl 8) or
                        (tagData[pos + 9].toInt() and 0xFF)
                    val isUnsync = (frameFlags and 0x0002) != 0
                    val payload = if (isUnsync) {
                        deUnsync(tagData, bodyStart, frameSize)
                    } else {
                        tagData.copyOfRange(bodyStart, bodyStart + frameSize)
                    }
                    extractFromApic(payload)?.let { return it }
                }
                pos = bodyStart + frameSize
            }
        }
        return null
    }

    private fun extractFromPicV22(data: ByteArray, start: Int, length: Int): ByteArray? {
        if (length < 6) return null
        val end = start + length
        val encoding = data[start].toInt() and 0xFF
        // 3 bytes image format ("JPG", "PNG") + 1 byte picture type
        var cursor = start + 5
        cursor = skipEncodedString(data, cursor, end, encoding) ?: return null
        val imgSize = end - cursor
        if (imgSize !in 16..MAX_IMAGE_BYTES) return null
        return data.copyOfRange(cursor, end)
    }

    private fun extractFromApic(payload: ByteArray): ByteArray? {
        if (payload.size < 6) return null
        val encoding = payload[0].toInt() and 0xFF
        // Skip null-terminated MIME string (always ISO-8859-1)
        var cursor = 1
        while (cursor < payload.size && payload[cursor] != 0.toByte()) {
            cursor++
        }
        if (cursor + 2 >= payload.size) return null
        cursor++ // skip MIME terminator
        cursor++ // skip picture type byte
        cursor = skipEncodedString(payload, cursor, payload.size, encoding) ?: return null
        val imgSize = payload.size - cursor
        if (imgSize !in 16..MAX_IMAGE_BYTES) return null
        return payload.copyOfRange(cursor, payload.size)
    }

    private fun skipEncodedString(data: ByteArray, start: Int, end: Int, encoding: Int): Int? {
        val isUtf16 = encoding == 1 || encoding == 2
        var i = start
        if (isUtf16) {
            while (i + 1 < end) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
                    return i + 2
                }
                i += 2
            }
            return null
        } else {
            while (i < end) {
                if (data[i] == 0.toByte()) {
                    return i + 1
                }
                i++
            }
            return null
        }
    }

    private fun parseFlacPicture(prefix: ByteArray, stream: InputStream): ByteArray? {
        var isLast = false
        var prefOffset = 0

        fun readBytes(count: Int): ByteArray? {
            if (count < 0 || count > MAX_IMAGE_BYTES) return null
            val out = ByteArray(count)
            var filled = 0
            while (filled < count && prefOffset < prefix.size) {
                out[filled++] = prefix[prefOffset++]
            }
            while (filled < count) {
                val read = stream.read(out, filled, count - filled)
                if (read <= 0) return null
                filled += read
            }
            return out
        }

        while (!isLast) {
            val blockHeader = readBytes(4) ?: return null
            val first = blockHeader[0].toInt() and 0xFF
            isLast = (first and 0x80) != 0
            val blockType = first and 0x7F
            val blockLength = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)
            if (blockType == 6) { // METADATA_BLOCK_PICTURE
                val block = readBytes(blockLength) ?: return null
                if (block.size < 32) return null
                var p = 4 // picture type
                val mimeLen = readIntBE(block, p)
                p += 4 + mimeLen
                if (p + 4 > block.size) return null
                val descLen = readIntBE(block, p)
                p += 4 + descLen + 16 // skip width, height, depth, colors
                if (p + 4 > block.size) return null
                val dataLen = readIntBE(block, p)
                p += 4
                if (dataLen in 16..MAX_IMAGE_BYTES && p + dataLen <= block.size) {
                    return block.copyOfRange(p, p + dataLen)
                }
                return null
            } else {
                // Skip non-picture metadata block safely
                var remaining = blockLength
                while (remaining > 0) {
                    if (prefOffset < prefix.size) {
                        val take = min(remaining, prefix.size - prefOffset)
                        prefOffset += take
                        remaining -= take
                    } else {
                        val skipped = stream.skip(remaining.toLong())
                        if (skipped <= 0L) {
                            val b = stream.read()
                            if (b < 0) return null
                            remaining--
                        } else {
                            remaining -= skipped.toInt()
                        }
                    }
                }
            }
        }
        return null
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimensionPx || bounds.outHeight / sampleSize > maxDimensionPx) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }

    private fun readSynchsafeInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun readIntBE(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }

    private fun deUnsync(data: ByteArray, start: Int, length: Int): ByteArray {
        val out = ByteArray(length)
        var outLen = 0
        var i = start
        val end = start + length
        while (i < end) {
            val b = data[i]
            out[outLen++] = b
            if (b == 0xFF.toByte() && i + 1 < end && data[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.copyOf(outLen)
    }

    private fun readExactOrLess(stream: InputStream, count: Int): ByteArray {
        val buffer = ByteArray(count)
        var total = 0
        while (total < count) {
            val read = stream.read(buffer, total, count - total)
            if (read <= 0) break
            total += read
        }
        return if (total == count) buffer else buffer.copyOf(total)
    }
}
