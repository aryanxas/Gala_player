package com.example.video

import android.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import javax.crypto.AEADBadTagException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivateVaultCryptoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleMeta(vaultId: String, sizeBytes: Long) = PrivateVaultCrypto.DecryptedVaultMeta(
        vaultId = vaultId,
        originalFileName = "sample_clip.mp4",
        mimeType = "video/mp4",
        durationMs = 12_345L,
        width = 1920,
        height = 1080,
        sizeBytes = sizeBytes,
        dateAddedSec = 1_700_000_000L,
        originalFolderName = "Camera",
        thumbnailJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
    )

    @Test
    fun roundTripMultiChunkEncryptSeekAndDecryptWithUserAndMasterPasswords() {
        val plainSize = PrivateVaultCrypto.DEFAULT_CHUNK_SIZE * 2 + 1234
        val plaintext = ByteArray(plainSize) { idx -> (idx * 31 + 7).toByte() }
        val userPw = "secret-pin-4321".toCharArray()
        val encFile = tempFolder.newFile("roundtrip.enc")

        val written = FileOutputStream(encFile).use { out ->
            PrivateVaultCrypto.encryptStreamToVault(
                input = ByteArrayInputStream(plaintext),
                output = out,
                meta = sampleMeta("0123456789abcdef0123456789abcdef", plainSize.toLong()),
                expectedPlainSize = plainSize.toLong(),
                userPassword = userPw
            )
        }
        assertEquals(plainSize.toLong(), written)
        assertTrue(PrivateVaultCrypto.patchPlainSize(encFile, written))

        RandomAccessFile(encFile, "r").use { raf ->
            val header = PrivateVaultCrypto.readHeader(raf)
            assertEquals(PrivateVaultCrypto.FORMAT_VERSION_AAD, header.version)
            assertEquals(plainSize.toLong(), header.plainSizeBytes)
            assertEquals(PrivateVaultCrypto.WRAP_MODE_PASSWORD, header.wrapMode)

            val userDek = PrivateVaultCrypto.unwrapDek(header, userPw, useMaster = false)
            val masterDek = PrivateVaultCrypto.unwrapDek(
                header,
                PrivateVaultCrypto.MASTER_RECOVERY_PASSWORD.toCharArray(),
                useMaster = true
            )
            assertArrayEquals(userDek, masterDek)

            val decodedMeta = PrivateVaultCrypto.decodeMetaJson(PrivateVaultCrypto.decryptMeta(header, userDek))
            assertEquals("sample_clip.mp4", decodedMeta.originalFileName)
            assertEquals(1920, decodedMeta.width)

            // Random-access chunk seek (chunk 2 -> chunk 0 -> chunk 1)
            val chunk2 = PrivateVaultCrypto.decryptChunk(raf, header, userDek, 2L)
            assertEquals(1234, chunk2.size)
            assertArrayEquals(
                plaintext.copyOfRange(PrivateVaultCrypto.DEFAULT_CHUNK_SIZE * 2, plainSize),
                chunk2
            )
            val chunk0 = PrivateVaultCrypto.decryptChunk(raf, header, userDek, 0L)
            assertArrayEquals(
                plaintext.copyOfRange(0, PrivateVaultCrypto.DEFAULT_CHUNK_SIZE),
                chunk0
            )
            val chunk1 = PrivateVaultCrypto.decryptChunk(raf, header, userDek, 1L)
            assertArrayEquals(
                plaintext.copyOfRange(PrivateVaultCrypto.DEFAULT_CHUNK_SIZE, PrivateVaultCrypto.DEFAULT_CHUNK_SIZE * 2),
                chunk1
            )

            // Full stream restore
            val out = ByteArrayOutputStream(plainSize)
            val restoredBytes = PrivateVaultCrypto.decryptFileToStream(raf, header, masterDek, out)
            assertEquals(plainSize.toLong(), restoredBytes)
            assertArrayEquals(plaintext, out.toByteArray())
        }
    }

    @Test
    fun unknownExpectedPlainSizeIsPatchedInPlaceWithoutShiftingDataOffset() {
        val plaintext = ByteArray(4096) { it.toByte() }
        val userPw = "pw-unknown".toCharArray()
        val encFile = tempFolder.newFile("unknown_size.enc")

        val written = FileOutputStream(encFile).use { out ->
            PrivateVaultCrypto.encryptStreamToVault(
                input = ByteArrayInputStream(plaintext),
                output = out,
                meta = sampleMeta("abcdefabcdefabcdefabcdefabcdefab", 0L),
                expectedPlainSize = 0L,
                userPassword = userPw
            )
        }
        assertEquals(4096L, written)

        val offsetBefore = RandomAccessFile(encFile, "r").use { raf ->
            val h = PrivateVaultCrypto.readHeader(raf)
            assertEquals(0L, h.plainSizeBytes)
            h.dataOffset
        }

        assertTrue(PrivateVaultCrypto.patchPlainSize(encFile, written))

        RandomAccessFile(encFile, "r").use { raf ->
            val h = PrivateVaultCrypto.readHeader(raf)
            assertEquals(offsetBefore, h.dataOffset)
            assertEquals(4096L, h.plainSizeBytes)
            val dek = PrivateVaultCrypto.unwrapDek(h, userPw, useMaster = false)
            val chunk0 = PrivateVaultCrypto.decryptChunk(raf, h, dek, 0L)
            assertArrayEquals(plaintext, chunk0)
        }
    }

    @Test
    fun wrongPasswordAndTamperedAadAreRejected() {
        val plaintext = "hello private vault".toByteArray(Charsets.UTF_8)
        val userPw = "correct-horse".toCharArray()
        val encFile = tempFolder.newFile("tamper.enc")

        FileOutputStream(encFile).use { out ->
            PrivateVaultCrypto.encryptStreamToVault(
                input = ByteArrayInputStream(plaintext),
                output = out,
                meta = sampleMeta("11112222333344445555666677778888", plaintext.size.toLong()),
                expectedPlainSize = plaintext.size.toLong(),
                userPassword = userPw
            )
        }

        RandomAccessFile(encFile, "r").use { raf ->
            val header = PrivateVaultCrypto.readHeader(raf)
            try {
                PrivateVaultCrypto.unwrapDek(header, "wrong-password".toCharArray(), useMaster = false)
                fail("Expected AEADBadTagException for wrong password")
            } catch (_: AEADBadTagException) {
                // Expected
            }

            val dek = PrivateVaultCrypto.unwrapDek(header, userPw, useMaster = false)
            val tamperedHeader = header.copy(chunkSize = header.chunkSize + 1024)
            try {
                PrivateVaultCrypto.decryptMeta(tamperedHeader, dek)
                fail("Expected AEADBadTagException when header chunkSize AAD is tampered")
            } catch (_: AEADBadTagException) {
                // Expected
            }
        }
    }

    @Test
    fun legacyV1UnAadedFileStillDecryptsCleanly() {
        val plaintext = "legacy v1 payload".toByteArray(Charsets.UTF_8)
        val userPw = "legacy-pass".toCharArray()
        val dek = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.KEY_BYTES)
        val userSalt = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.SALT_BYTES)
        val masterSalt = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.SALT_BYTES)
        val baseNonce = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.BASE_NONCE_BYTES)
        val userKek = PrivateVaultCrypto.deriveKey(userPw, userSalt, PrivateVaultCrypto.PBKDF2_ITERATIONS)
        val masterKek = PrivateVaultCrypto.deriveKey(
            PrivateVaultCrypto.MASTER_RECOVERY_PASSWORD.toCharArray(),
            masterSalt,
            PrivateVaultCrypto.PBKDF2_ITERATIONS
        )
        val encMeta = PrivateVaultCrypto.encryptGcm(dek, PrivateVaultCrypto.encodeMetaJson(sampleMeta("aaaa1111bbbb2222cccc3333dddd4444", plaintext.size.toLong())))
        val headerJson = JSONObject()
            .put("v", PrivateVaultCrypto.FORMAT_VERSION)
            .put("userSalt", Base64.encodeToString(userSalt, Base64.NO_WRAP))
            .put("userWrappedDek", Base64.encodeToString(PrivateVaultCrypto.wrapDek(dek, userKek), Base64.NO_WRAP))
            .put("masterSalt", Base64.encodeToString(masterSalt, Base64.NO_WRAP))
            .put("masterWrappedDek", Base64.encodeToString(PrivateVaultCrypto.wrapDek(dek, masterKek), Base64.NO_WRAP))
            .put("encMeta", Base64.encodeToString(encMeta, Base64.NO_WRAP))
            .put("baseNonce", Base64.encodeToString(baseNonce, Base64.NO_WRAP))
            .put("chunkSize", PrivateVaultCrypto.DEFAULT_CHUNK_SIZE)
            .put("plainSize", plaintext.size.toLong())
            .toString()
            .toByteArray(Charsets.UTF_8)

        val encFile: File = tempFolder.newFile("legacy_v1.enc")
        FileOutputStream(encFile).use { out ->
            out.write(PrivateVaultCrypto.MAGIC.toByteArray(Charsets.US_ASCII))
            out.write(ByteBuffer.allocate(4).putInt(headerJson.size).array())
            out.write(headerJson)
            out.write(ByteBuffer.allocate(4).putInt(plaintext.size).array())
            val nonce = PrivateVaultCrypto.buildChunkNonce(baseNonce, 0L)
            out.write(PrivateVaultCrypto.encryptGcm(dek, plaintext, customIv = nonce))
        }

        RandomAccessFile(encFile, "r").use { raf ->
            val header = PrivateVaultCrypto.readHeader(raf)
            assertEquals(1, header.version)
            val unwrapped = PrivateVaultCrypto.unwrapDek(header, userPw, useMaster = false)
            val meta = PrivateVaultCrypto.decodeMetaJson(PrivateVaultCrypto.decryptMeta(header, unwrapped))
            assertEquals("sample_clip.mp4", meta.originalFileName)
            val chunk0 = PrivateVaultCrypto.decryptChunk(raf, header, unwrapped, 0L)
            assertArrayEquals(plaintext, chunk0)
        }
    }

    @Test
    fun vaultKekWrapModeRoundTripsAndMasterCheckWorks() {
        val vaultKek = PrivateVaultCrypto.randomBytes(PrivateVaultCrypto.KEY_BYTES)
        val plaintext = "envelope kek test data".toByteArray(Charsets.UTF_8)
        val encFile = tempFolder.newFile("envelope.enc")

        FileOutputStream(encFile).use { out ->
            PrivateVaultCrypto.encryptStreamToVault(
                input = ByteArrayInputStream(plaintext),
                output = out,
                meta = sampleMeta("99998888777766665555444433332222", plaintext.size.toLong()),
                expectedPlainSize = plaintext.size.toLong(),
                userPassword = CharArray(0),
                userKekOverride = vaultKek
            )
        }

        RandomAccessFile(encFile, "r").use { raf ->
            val header = PrivateVaultCrypto.readHeader(raf)
            assertEquals(PrivateVaultCrypto.WRAP_MODE_VAULT_KEK, header.wrapMode)
            val dek = PrivateVaultCrypto.unwrapDekWithKek(header, vaultKek)
            val chunk0 = PrivateVaultCrypto.decryptChunk(raf, header, dek, 0L)
            assertArrayEquals(plaintext, chunk0)
        }

        assertTrue(PrivateVaultCrypto.isMasterRecoveryPassword(PrivateVaultCrypto.MASTER_RECOVERY_PASSWORD.toCharArray()))
        assertFalse(PrivateVaultCrypto.isMasterRecoveryPassword("wrong".toCharArray()))

        val baseNonce = byteArrayOf(1, 2, 3, 4)
        val n0 = PrivateVaultCrypto.buildChunkNonce(baseNonce, 0L)
        val n1 = PrivateVaultCrypto.buildChunkNonce(baseNonce, 1L)
        val nLarge = PrivateVaultCrypto.buildChunkNonce(baseNonce, 0x0102030405060708L)
        assertFalse(n0.contentEquals(n1))
        assertFalse(n1.contentEquals(nLarge))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 1, 2, 3, 4, 5, 6, 7, 8), nLarge)
    }

    @Test
    fun formatUtilsHandlesSizesAndDurations() {
        assertEquals("0 B", VideoFormatUtils.formatSize(0L))
        assertEquals("1.00 MB", VideoFormatUtils.formatSize(1024L * 1024L))
        assertEquals("00:05", VideoFormatUtils.formatDuration(5_000L))
        assertEquals("1:01:02", VideoFormatUtils.formatDuration(3_662_000L))
    }

    @Test
    fun pbkdf2FallbackMatchesPlatformSecretKeyFactory() {
        val salt = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)
        val asciiPw = "vault-pass-2026".toCharArray()
        val expectedAscii = PrivateVaultCrypto.deriveKey(asciiPw.copyOf(), salt, 2_000)
        val fallbackAscii = PrivateVaultCrypto.deriveKeyPbkdf2HmacSha256Fallback(asciiPw, salt, 2_000, PrivateVaultCrypto.KEY_BYTES)
        assertArrayEquals(expectedAscii, fallbackAscii)

        // Verify multi-block output length (> 32 bytes)
        val longFallback = PrivateVaultCrypto.deriveKeyPbkdf2HmacSha256Fallback("abc".toCharArray(), salt, 5, 48)
        assertEquals(48, longFallback.size)
    }
}
