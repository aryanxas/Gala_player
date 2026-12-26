package com.example.video

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic primitives and binary container format for the GALA Private Video Vault.
 *
 * File format (`.enc`):
 * - Magic: 8 bytes ASCII `"GALAVLT1"`
 * - Header length: 4 bytes big-endian Int
 * - Header JSON (UTF-8):
 *     - `v`: format version (`1`)
 *     - `userSalt`, `userWrappedDek`: random DEK wrapped with user's custom password (AES-256-GCM)
 *     - `masterSalt`, `masterWrappedDek`: same random DEK wrapped with recovery password (AES-256-GCM)
 *     - `encMeta`: JSON metadata (original filename, mimeType, duration, dimensions, size, JPEG thumb)
 *                  encrypted with the random DEK (AES-256-GCM)
 *     - `baseNonce`: 4-byte random prefix combined with 8-byte chunk index for unique GCM nonces
 *     - `chunkSize`: plaintext bytes per chunk (`1_048_576` = 1 MB)
 *     - `plainSize`: exact plaintext video length in bytes
 *     - `dataOffset`: byte offset in `.enc` where chunk 0 starts
 * - Chunk stream: repeated `[4-byte big-endian plainChunkLen][AES-256-GCM ciphertext + 16-byte tag]`.
 *
 * Chunked AES-256-GCM provides both authenticated integrity and O(1) random-access seeking
 * in memory without writing unencrypted video bytes to disk.
 */
object PrivateVaultCrypto {

    const val MAGIC = "GALAVLT1"
    const val FORMAT_VERSION = 1
    const val DEFAULT_CHUNK_SIZE = 1024 * 1024 // 1 MB
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = 16
    const val GCM_IV_BYTES = 12
    const val KEY_BYTES = 32 // AES-256
    const val SALT_BYTES = 16
    const val BASE_NONCE_BYTES = 4
    const val PBKDF2_ITERATIONS = 100_000

    /**
     * Hardcoded recovery master password explicitly requested for Private Folder recovery
     * and dual-DEK unwrapping.
     */
    const val MASTER_RECOVERY_PASSWORD: String = "Aryansingh1029"

    private val MAGIC_BYTES = MAGIC.toByteArray(Charsets.US_ASCII)
    private val secureRandom = SecureRandom()

    data class PasswordVerifier(
        val saltBase64: String,
        val hashBase64: String,
        val iterations: Int = PBKDF2_ITERATIONS
    )

    data class VaultFileHeader(
        val version: Int,
        val userSalt: ByteArray,
        val userWrappedDek: ByteArray,
        val masterSalt: ByteArray,
        val masterWrappedDek: ByteArray,
        val encMeta: ByteArray,
        val baseNonce: ByteArray,
        val chunkSize: Int,
        val plainSizeBytes: Long,
        val dataOffset: Long
    )

    data class DecryptedVaultMeta(
        val vaultId: String,
        val originalFileName: String,
        val mimeType: String,
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val sizeBytes: Long,
        val dateAddedSec: Long,
        val originalFolderName: String,
        val thumbnailJpeg: ByteArray?
    )

    fun randomBytes(length: Int): ByteArray = ByteArray(length).also { secureRandom.nextBytes(it) }

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BYTES * 8)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun createPasswordVerifier(password: CharArray): PasswordVerifier {
        val salt = randomBytes(SALT_BYTES)
        val hash = deriveKey(password, salt, PBKDF2_ITERATIONS)
        val encodedHash = Base64.encodeToString(hash, Base64.NO_WRAP)
        hash.fill(0)
        return PasswordVerifier(
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            hashBase64 = encodedHash,
            iterations = PBKDF2_ITERATIONS
        )
    }

    fun verifyUserPassword(candidate: CharArray, verifier: PasswordVerifier): Boolean {
        val salt = runCatching { Base64.decode(verifier.saltBase64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(verifier.hashBase64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actual = deriveKey(candidate, salt, verifier.iterations)
        return try {
            MessageDigest.isEqual(actual, expected)
        } finally {
            actual.fill(0)
            expected.fill(0)
        }
    }

    fun isMasterRecoveryPassword(candidate: CharArray): Boolean {
        val expectedBytes = MASTER_RECOVERY_PASSWORD.toByteArray(Charsets.UTF_8)
        val actualBytes = String(candidate).toByteArray(Charsets.UTF_8)
        return try {
            MessageDigest.isEqual(actualBytes, expectedBytes)
        } finally {
            actualBytes.fill(0)
            expectedBytes.fill(0)
        }
    }

    /** Encrypts plaintext with AES-256-GCM and returns `[12-byte IV][ciphertext+tag]`. */
    fun encryptGcm(key: ByteArray, plaintext: ByteArray, customIv: ByteArray? = null): ByteArray {
        val iv = customIv ?: randomBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext)
        return if (customIv != null) {
            ct
        } else {
            ByteArray(iv.size + ct.size).also { out ->
                System.arraycopy(iv, 0, out, 0, iv.size)
                System.arraycopy(ct, 0, out, iv.size, ct.size)
            }
        }
    }

    /** Decrypts `[12-byte IV][ciphertext+tag]` with AES-256-GCM. */
    fun decryptGcm(key: ByteArray, ivAndCiphertext: ByteArray, customIv: ByteArray? = null): ByteArray {
        val iv: ByteArray
        val ct: ByteArray
        if (customIv != null) {
            iv = customIv
            ct = ivAndCiphertext
        } else {
            require(ivAndCiphertext.size > GCM_IV_BYTES + GCM_TAG_BYTES) { "Invalid GCM payload" }
            iv = ivAndCiphertext.copyOfRange(0, GCM_IV_BYTES)
            ct = ivAndCiphertext.copyOfRange(GCM_IV_BYTES, ivAndCiphertext.size)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    fun buildChunkNonce(baseNonce: ByteArray, chunkIndex: Long): ByteArray {
        val nonce = ByteArray(GCM_IV_BYTES)
        System.arraycopy(baseNonce, 0, nonce, 0, BASE_NONCE_BYTES)
        val idxBuf = ByteBuffer.allocate(8).putLong(chunkIndex).array()
        System.arraycopy(idxBuf, 0, nonce, BASE_NONCE_BYTES, 8)
        return nonce
    }

    fun wrapDek(dek: ByteArray, kek: ByteArray): ByteArray = encryptGcm(kek, dek)

    fun unwrapDek(header: VaultFileHeader, password: CharArray, useMaster: Boolean): ByteArray {
        val salt = if (useMaster) header.masterSalt else header.userSalt
        val wrapped = if (useMaster) header.masterWrappedDek else header.userWrappedDek
        val kek = deriveKey(password, salt, PBKDF2_ITERATIONS)
        return try {
            decryptGcm(kek, wrapped)
        } finally {
            kek.fill(0)
        }
    }

    fun encodeMetaJson(meta: DecryptedVaultMeta): ByteArray {
        val obj = JSONObject()
            .put("id", meta.vaultId)
            .put("name", meta.originalFileName)
            .put("mime", meta.mimeType)
            .put("dur", meta.durationMs)
            .put("w", meta.width)
            .put("h", meta.height)
            .put("size", meta.sizeBytes)
            .put("added", meta.dateAddedSec)
            .put("folder", meta.originalFolderName)
        if (meta.thumbnailJpeg != null && meta.thumbnailJpeg.isNotEmpty()) {
            obj.put("thumb", Base64.encodeToString(meta.thumbnailJpeg, Base64.NO_WRAP))
        }
        return obj.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeMetaJson(bytes: ByteArray): DecryptedVaultMeta {
        val obj = JSONObject(String(bytes, Charsets.UTF_8))
        val thumbB64 = obj.optString("thumb", "")
        val thumb = if (thumbB64.isNotBlank()) {
            runCatching { Base64.decode(thumbB64, Base64.NO_WRAP) }.getOrNull()
        } else null
        return DecryptedVaultMeta(
            vaultId = obj.optString("id"),
            originalFileName = obj.optString("name", "private_video.mp4"),
            mimeType = obj.optString("mime", "video/mp4"),
            durationMs = obj.optLong("dur", 0L),
            width = obj.optInt("w", 0),
            height = obj.optInt("h", 0),
            sizeBytes = obj.optLong("size", 0L),
            dateAddedSec = obj.optLong("added", System.currentTimeMillis() / 1000L),
            originalFolderName = obj.optString("folder", "Videos"),
            thumbnailJpeg = thumb
        )
    }

    /**
     * Streams plaintext [input] into an encrypted chunked AES-256-GCM `.enc` file at [output].
     * Wraps the random DEK twice: once with [userPassword] and once with [MASTER_RECOVERY_PASSWORD].
     */
    fun encryptStreamToVault(
        input: InputStream,
        output: OutputStream,
        meta: DecryptedVaultMeta,
        expectedPlainSize: Long,
        userPassword: CharArray,
        onProgress: (Float) -> Unit = {}
    ): Long {
        val dek = randomBytes(KEY_BYTES)
        val userSalt = randomBytes(SALT_BYTES)
        val masterSalt = randomBytes(SALT_BYTES)
        val baseNonce = randomBytes(BASE_NONCE_BYTES)
        val userKek = deriveKey(userPassword, userSalt, PBKDF2_ITERATIONS)
        val masterChars = MASTER_RECOVERY_PASSWORD.toCharArray()
        val masterKek = deriveKey(masterChars, masterSalt, PBKDF2_ITERATIONS)
        masterChars.fill('\u0000')

        return try {
            val userWrapped = wrapDek(dek, userKek)
            val masterWrapped = wrapDek(dek, masterKek)
            val metaPlain = encodeMetaJson(meta)
            val encMeta = encryptGcm(dek, metaPlain)
            metaPlain.fill(0)

            val headerObj = JSONObject()
                .put("v", FORMAT_VERSION)
                .put("userSalt", Base64.encodeToString(userSalt, Base64.NO_WRAP))
                .put("userWrappedDek", Base64.encodeToString(userWrapped, Base64.NO_WRAP))
                .put("masterSalt", Base64.encodeToString(masterSalt, Base64.NO_WRAP))
                .put("masterWrappedDek", Base64.encodeToString(masterWrapped, Base64.NO_WRAP))
                .put("encMeta", Base64.encodeToString(encMeta, Base64.NO_WRAP))
                .put("baseNonce", Base64.encodeToString(baseNonce, Base64.NO_WRAP))
                .put("chunkSize", DEFAULT_CHUNK_SIZE)
                // Reserve fixed 20-digit zero-padded string for plainSize & dataOffset isn't needed if we
                // compute plainSize up front when known or patch after via RandomAccessFile.
                .put("plainSize", expectedPlainSize.coerceAtLeast(0L))

            val headerBytes = headerObj.toString().toByteArray(Charsets.UTF_8)
            output.write(MAGIC_BYTES)
            output.write(ByteBuffer.allocate(4).putInt(headerBytes.size).array())
            output.write(headerBytes)

            val buffer = ByteArray(DEFAULT_CHUNK_SIZE)
            val lenBuf = ByteArray(4)
            var chunkIndex = 0L
            var totalWrittenPlain = 0L

            while (true) {
                val readCount = readFully(input, buffer)
                if (readCount <= 0) break
                val slice = if (readCount == buffer.size) buffer else buffer.copyOf(readCount)
                val nonce = buildChunkNonce(baseNonce, chunkIndex)
                val encChunk = encryptGcm(dek, slice, customIv = nonce)
                ByteBuffer.wrap(lenBuf).putInt(readCount)
                output.write(lenBuf)
                output.write(encChunk)
                totalWrittenPlain += readCount
                chunkIndex++
                if (expectedPlainSize > 0L) {
                    onProgress((totalWrittenPlain.toFloat() / expectedPlainSize.toFloat()).coerceIn(0f, 1f))
                }
            }
            output.flush()
            totalWrittenPlain
        } finally {
            dek.fill(0)
            userKek.fill(0)
            masterKek.fill(0)
        }
    }

    /** Reads the JSON header from an `.enc` file without decrypting video bytes. */
    fun readHeader(raf: RandomAccessFile): VaultFileHeader {
        raf.seek(0L)
        val magic = ByteArray(MAGIC_BYTES.size)
        raf.readFully(magic)
        require(MessageDigest.isEqual(magic, MAGIC_BYTES)) { "Invalid vault file magic" }
        val headerLen = raf.readInt()
        require(headerLen in 16..16 * 1024 * 1024) { "Invalid vault header length" }
        val headerBytes = ByteArray(headerLen)
        raf.readFully(headerBytes)
        val obj = JSONObject(String(headerBytes, Charsets.UTF_8))
        val dataOffset = (MAGIC_BYTES.size + 4 + headerLen).toLong()
        return VaultFileHeader(
            version = obj.optInt("v", FORMAT_VERSION),
            userSalt = Base64.decode(obj.getString("userSalt"), Base64.NO_WRAP),
            userWrappedDek = Base64.decode(obj.getString("userWrappedDek"), Base64.NO_WRAP),
            masterSalt = Base64.decode(obj.getString("masterSalt"), Base64.NO_WRAP),
            masterWrappedDek = Base64.decode(obj.getString("masterWrappedDek"), Base64.NO_WRAP),
            encMeta = Base64.decode(obj.getString("encMeta"), Base64.NO_WRAP),
            baseNonce = Base64.decode(obj.getString("baseNonce"), Base64.NO_WRAP),
            chunkSize = obj.optInt("chunkSize", DEFAULT_CHUNK_SIZE),
            plainSizeBytes = obj.optLong("plainSize", 0L),
            dataOffset = dataOffset
        )
    }

    /** Decrypts and returns a single chunk [chunkIndex] from an open [RandomAccessFile]. */
    fun decryptChunk(
        raf: RandomAccessFile,
        header: VaultFileHeader,
        dek: ByteArray,
        chunkIndex: Long
    ): ByteArray {
        val fullChunkRecordSize = 4L + header.chunkSize.toLong() + GCM_TAG_BYTES.toLong()
        val filePos = header.dataOffset + chunkIndex * fullChunkRecordSize
        if (filePos + 4L > raf.length()) return ByteArray(0)
        raf.seek(filePos)
        val plainLen = raf.readInt()
        if (plainLen <= 0 || plainLen > header.chunkSize) return ByteArray(0)
        val encLen = plainLen + GCM_TAG_BYTES
        val encBuf = ByteArray(encLen)
        raf.readFully(encBuf)
        val nonce = buildChunkNonce(header.baseNonce, chunkIndex)
        return decryptGcm(dek, encBuf, customIv = nonce)
    }

    /** Streams full decryption of an `.enc` file into [output] (for "Unlock & Move Out"). */
    fun decryptFileToStream(
        raf: RandomAccessFile,
        header: VaultFileHeader,
        dek: ByteArray,
        output: OutputStream,
        onProgress: (Float) -> Unit = {}
    ): Long {
        var chunkIndex = 0L
        var totalPlain = 0L
        val fullChunkRecordSize = 4L + header.chunkSize.toLong() + GCM_TAG_BYTES.toLong()
        while (true) {
            val filePos = header.dataOffset + chunkIndex * fullChunkRecordSize
            if (filePos + 4L > raf.length()) break
            val plain = decryptChunk(raf, header, dek, chunkIndex)
            if (plain.isEmpty()) break
            output.write(plain)
            totalPlain += plain.size
            plain.fill(0)
            chunkIndex++
            if (header.plainSizeBytes > 0L) {
                onProgress((totalPlain.toFloat() / header.plainSizeBytes.toFloat()).coerceIn(0f, 1f))
            }
        }
        output.flush()
        return totalPlain
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    /** Reads all bytes of a stream (utility for small metadata buffers). */
    fun readSmallStream(input: InputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            baos.write(buf, 0, n)
        }
        return baos.toByteArray()
    }
}
