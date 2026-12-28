package com.example.video

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.CharBuffer
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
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
 *     - `v`: format version (`1` legacy, `2` header-AAD + fixed-width plainSize + kdfIter)
 *     - `kdfIter`: PBKDF2 iteration count used for password-derived KEKs (defaults to `100_000`)
 *     - `wrapMode`: `"password"` (default) or `"vaultKek"` (DEK wrapped with single vault envelope KEK)
 *     - `userSalt`, `userWrappedDek`: random DEK wrapped with user's custom password or vaultKek (AES-256-GCM)
 *     - `masterSalt`, `masterWrappedDek`: same random DEK wrapped with recovery password (AES-256-GCM)
 *     - `encMeta`: JSON metadata (original filename, mimeType, duration, dimensions, size, JPEG thumb)
 *                  encrypted with the random DEK (AES-256-GCM)
 *     - `baseNonce`: 4-byte random prefix combined with 8-byte chunk index for unique GCM nonces
 *     - `chunkSize`: plaintext bytes per chunk (`1_048_576` = 1 MB)
 *     - `plainSize`: initial plaintext video length estimate in bytes (kept for v1 compatibility)
 *     - `pSizeFixed`: fixed 20-digit zero-padded exact plaintext byte length patched after streaming
 * - Chunk stream: repeated `[4-byte big-endian plainChunkLen][AES-256-GCM ciphertext + 16-byte tag]`.
 *
 * Chunked AES-256-GCM provides both authenticated integrity and O(1) random-access seeking
 * in memory without writing unencrypted video bytes to disk.
 */
object PrivateVaultCrypto {

    const val MAGIC = "GALAVLT1"
    const val FORMAT_VERSION = 1
    const val FORMAT_VERSION_AAD = 2
    const val DEFAULT_CHUNK_SIZE = 1024 * 1024 // 1 MB
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = 16
    const val GCM_IV_BYTES = 12
    const val KEY_BYTES = 32 // AES-256
    const val SALT_BYTES = 16
    const val BASE_NONCE_BYTES = 4
    const val PBKDF2_ITERATIONS = 100_000
    const val WRAP_MODE_PASSWORD = "password"
    const val WRAP_MODE_VAULT_KEK = "vaultKek"
    private const val FIXED_PLAIN_SIZE_KEY = "pSizeFixed"
    private const val FIXED_PLAIN_SIZE_WIDTH = 20
    private const val MAX_HEADER_BYTES = 4 * 1024 * 1024 // 4 MB safety cap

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
        val dataOffset: Long,
        val kdfIterations: Int = PBKDF2_ITERATIONS,
        val wrapMode: String = WRAP_MODE_PASSWORD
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
        } catch (_: NoSuchAlgorithmException) {
            // PBKDF2WithHmacSHA256 in SecretKeyFactory requires API 26+; fall back to RFC 2898 HmacSHA256 on API 24-25.
            deriveKeyPbkdf2HmacSha256Fallback(password, salt, iterations, KEY_BYTES)
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Pure JCA PBKDF2-HMAC-SHA256 (RFC 2898 / RFC 6070) using HmacSHA256 (available since API 1),
     * producing byte-identical output to SecretKeyFactory("PBKDF2WithHmacSHA256") on API 26+.
     */
    internal fun deriveKeyPbkdf2HmacSha256Fallback(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int = KEY_BYTES
    ): ByteArray {
        require(iterations >= 1) { "iterations must be >= 1" }
        require(keyLengthBytes >= 1) { "keyLengthBytes must be >= 1" }
        val encodedBuf = Charsets.UTF_8.encode(CharBuffer.wrap(password))
        val passwordBytes = ByteArray(encodedBuf.remaining())
        encodedBuf.get(passwordBytes)
        if (encodedBuf.hasArray()) encodedBuf.array().fill(0)

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
        passwordBytes.fill(0)

        val hLen = mac.macLength
        val blocks = (keyLengthBytes + hLen - 1) / hLen
        val out = ByteArray(blocks * hLen)
        val saltAndIndex = ByteArray(salt.size + 4)
        System.arraycopy(salt, 0, saltAndIndex, 0, salt.size)

        try {
            var u = ByteArray(hLen)
            val t = ByteArray(hLen)
            for (block in 1..blocks) {
                saltAndIndex[salt.size] = ((block ushr 24) and 0xFF).toByte()
                saltAndIndex[salt.size + 1] = ((block ushr 16) and 0xFF).toByte()
                saltAndIndex[salt.size + 2] = ((block ushr 8) and 0xFF).toByte()
                saltAndIndex[salt.size + 3] = (block and 0xFF).toByte()

                u = mac.doFinal(saltAndIndex)
                System.arraycopy(u, 0, t, 0, hLen)

                for (iter in 2..iterations) {
                    u = mac.doFinal(u)
                    for (j in 0 until hLen) {
                        t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                    }
                }
                System.arraycopy(t, 0, out, (block - 1) * hLen, hLen)
            }
            u.fill(0)
            t.fill(0)
            return out.copyOf(keyLengthBytes)
        } finally {
            out.fill(0)
            saltAndIndex.fill(0)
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
        val charBuf = CharBuffer.wrap(candidate)
        val encodedBuf = Charsets.UTF_8.encode(charBuf)
        val actualBytes = ByteArray(encodedBuf.remaining())
        encodedBuf.get(actualBytes)
        if (encodedBuf.hasArray()) {
            encodedBuf.array().fill(0)
        }
        return try {
            MessageDigest.isEqual(actualBytes, expectedBytes)
        } finally {
            actualBytes.fill(0)
            expectedBytes.fill(0)
        }
    }

    fun buildMetaAad(version: Int, chunkSize: Int, baseNonce: ByteArray): ByteArray {
        val nonceB64 = Base64.encodeToString(baseNonce, Base64.NO_WRAP)
        return "GALAVLT|META|$version|$chunkSize|$nonceB64".toByteArray(Charsets.US_ASCII)
    }

    fun buildChunkAad(version: Int, chunkSize: Int, baseNonce: ByteArray, chunkIndex: Long, plainLen: Int): ByteArray {
        val nonceB64 = Base64.encodeToString(baseNonce, Base64.NO_WRAP)
        return "GALAVLT|CHUNK|$version|$chunkSize|$nonceB64|$chunkIndex|$plainLen".toByteArray(Charsets.US_ASCII)
    }

    /** Encrypts plaintext with AES-256-GCM and returns `[12-byte IV][ciphertext+tag]` (or just `[ct+tag]` with [customIv]). */
    fun encryptGcm(
        key: ByteArray,
        plaintext: ByteArray,
        customIv: ByteArray? = null,
        aad: ByteArray? = null,
        cipher: Cipher? = null,
        plaintextLength: Int = plaintext.size
    ): ByteArray {
        val iv = customIv ?: randomBytes(GCM_IV_BYTES)
        val activeCipher = cipher ?: Cipher.getInstance("AES/GCM/NoPadding")
        activeCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null && aad.isNotEmpty()) {
            activeCipher.updateAAD(aad)
        }
        val ct = activeCipher.doFinal(plaintext, 0, plaintextLength)
        return if (customIv != null) {
            ct
        } else {
            ByteArray(iv.size + ct.size).also { out ->
                System.arraycopy(iv, 0, out, 0, iv.size)
                System.arraycopy(ct, 0, out, iv.size, ct.size)
            }
        }
    }

    /** Decrypts `[12-byte IV][ciphertext+tag]` (or `[ct+tag]` with [customIv]) with AES-256-GCM. */
    fun decryptGcm(
        key: ByteArray,
        ivAndCiphertext: ByteArray,
        customIv: ByteArray? = null,
        aad: ByteArray? = null,
        cipher: Cipher? = null
    ): ByteArray {
        val iv: ByteArray
        val ctOffset: Int
        val ctLen: Int
        if (customIv != null) {
            iv = customIv
            ctOffset = 0
            ctLen = ivAndCiphertext.size
            require(ctLen >= GCM_TAG_BYTES) { "Invalid GCM payload" }
        } else {
            require(ivAndCiphertext.size > GCM_IV_BYTES + GCM_TAG_BYTES) { "Invalid GCM payload" }
            iv = ivAndCiphertext.copyOfRange(0, GCM_IV_BYTES)
            ctOffset = GCM_IV_BYTES
            ctLen = ivAndCiphertext.size - GCM_IV_BYTES
        }
        val activeCipher = cipher ?: Cipher.getInstance("AES/GCM/NoPadding")
        activeCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null && aad.isNotEmpty()) {
            activeCipher.updateAAD(aad)
        }
        return activeCipher.doFinal(ivAndCiphertext, ctOffset, ctLen)
    }

    /** Decrypts the encrypted header metadata JSON, applying header AAD for format v2+ files. */
    fun decryptMeta(header: VaultFileHeader, dek: ByteArray): ByteArray {
        val aad = if (header.version >= FORMAT_VERSION_AAD) {
            buildMetaAad(header.version, header.chunkSize, header.baseNonce)
        } else {
            null
        }
        return decryptGcm(dek, header.encMeta, aad = aad)
    }

    fun buildChunkNonce(baseNonce: ByteArray, chunkIndex: Long): ByteArray {
        val nonce = ByteArray(GCM_IV_BYTES)
        System.arraycopy(baseNonce, 0, nonce, 0, BASE_NONCE_BYTES)
        var v = chunkIndex
        for (i in 11 downTo BASE_NONCE_BYTES) {
            nonce[i] = (v and 0xFFL).toByte()
            v = v ushr 8
        }
        return nonce
    }

    fun wrapDek(dek: ByteArray, kek: ByteArray): ByteArray = encryptGcm(kek, dek)

    fun unwrapDek(header: VaultFileHeader, password: CharArray, useMaster: Boolean): ByteArray {
        val salt = if (useMaster) header.masterSalt else header.userSalt
        val wrapped = if (useMaster) header.masterWrappedDek else header.userWrappedDek
        val iterations = header.kdfIterations.coerceAtLeast(1)
        val kek = deriveKey(password, salt, iterations)
        return try {
            decryptGcm(kek, wrapped)
        } finally {
            kek.fill(0)
        }
    }

    fun unwrapDekWithKek(header: VaultFileHeader, kek: ByteArray): ByteArray =
        decryptGcm(kek, header.userWrappedDek)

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
     * Wraps the random DEK twice: once with [userKekOverride] (if provided, e.g. vault envelope KEK)
     * or PBKDF2([userPassword]), and once with [MASTER_RECOVERY_PASSWORD].
     *
     * Call [patchPlainSize] on the resulting file afterwards so `pSizeFixed` records the exact
     * written plaintext byte count even when [expectedPlainSize] was unknown (`0L`).
     */
    fun encryptStreamToVault(
        input: InputStream,
        output: OutputStream,
        meta: DecryptedVaultMeta,
        expectedPlainSize: Long,
        userPassword: CharArray,
        onProgress: (Float) -> Unit = {},
        userKekOverride: ByteArray? = null
    ): Long {
        val dek = randomBytes(KEY_BYTES)
        val userSalt = randomBytes(SALT_BYTES)
        val masterSalt = randomBytes(SALT_BYTES)
        val baseNonce = randomBytes(BASE_NONCE_BYTES)
        val ownsUserKek = userKekOverride == null
        val userKek = userKekOverride ?: deriveKey(userPassword, userSalt, PBKDF2_ITERATIONS)
        val wrapMode = if (userKekOverride != null) WRAP_MODE_VAULT_KEK else WRAP_MODE_PASSWORD
        val masterChars = MASTER_RECOVERY_PASSWORD.toCharArray()
        val masterKek = deriveKey(masterChars, masterSalt, PBKDF2_ITERATIONS)
        masterChars.fill('\u0000')
        val reusableCipher = Cipher.getInstance("AES/GCM/NoPadding")

        return try {
            val userWrapped = encryptGcm(userKek, dek, cipher = reusableCipher)
            val masterWrapped = encryptGcm(masterKek, dek, cipher = reusableCipher)
            val metaPlain = encodeMetaJson(meta)
            val metaAad = buildMetaAad(FORMAT_VERSION_AAD, DEFAULT_CHUNK_SIZE, baseNonce)
            val encMeta = encryptGcm(dek, metaPlain, aad = metaAad, cipher = reusableCipher)
            metaPlain.fill(0)

            val fixedPlainPlaceholder = formatFixedPlainSize(expectedPlainSize.coerceAtLeast(0L))
            val headerObj = JSONObject()
                .put("v", FORMAT_VERSION_AAD)
                .put("kdfIter", PBKDF2_ITERATIONS)
                .put("wrapMode", wrapMode)
                .put("userSalt", Base64.encodeToString(userSalt, Base64.NO_WRAP))
                .put("userWrappedDek", Base64.encodeToString(userWrapped, Base64.NO_WRAP))
                .put("masterSalt", Base64.encodeToString(masterSalt, Base64.NO_WRAP))
                .put("masterWrappedDek", Base64.encodeToString(masterWrapped, Base64.NO_WRAP))
                .put("encMeta", Base64.encodeToString(encMeta, Base64.NO_WRAP))
                .put("baseNonce", Base64.encodeToString(baseNonce, Base64.NO_WRAP))
                .put("chunkSize", DEFAULT_CHUNK_SIZE)
                .put("plainSize", expectedPlainSize.coerceAtLeast(0L))
                .put(FIXED_PLAIN_SIZE_KEY, fixedPlainPlaceholder)

            val headerBytes = headerObj.toString().toByteArray(Charsets.UTF_8)
            val lenBuf = ByteArray(4)
            writeIntBigEndian(lenBuf, headerBytes.size)
            output.write(MAGIC_BYTES)
            output.write(lenBuf)
            output.write(headerBytes)

            val buffer = ByteArray(DEFAULT_CHUNK_SIZE)
            var chunkIndex = 0L
            var totalWrittenPlain = 0L

            while (true) {
                val readCount = readFully(input, buffer)
                if (readCount <= 0) break
                val nonce = buildChunkNonce(baseNonce, chunkIndex)
                val chunkAad = buildChunkAad(FORMAT_VERSION_AAD, DEFAULT_CHUNK_SIZE, baseNonce, chunkIndex, readCount)
                val encChunk = encryptGcm(
                    key = dek,
                    plaintext = buffer,
                    customIv = nonce,
                    aad = chunkAad,
                    cipher = reusableCipher,
                    plaintextLength = readCount
                )
                writeIntBigEndian(lenBuf, readCount)
                output.write(lenBuf)
                output.write(encChunk)
                totalWrittenPlain += readCount
                chunkIndex++
                if (expectedPlainSize > 0L) {
                    onProgress((totalWrittenPlain.toFloat() / expectedPlainSize.toFloat()).coerceIn(0f, 1f))
                }
            }
            buffer.fill(0)
            output.flush()
            totalWrittenPlain
        } finally {
            dek.fill(0)
            if (ownsUserKek) userKek.fill(0)
            masterKek.fill(0)
        }
    }

    /**
     * Patches the fixed-width `pSizeFixed` ASCII field in the `.enc` header in-place without
     * changing header length or `dataOffset`. Safe for streaming inputs whose size wasn't known upfront.
     */
    fun patchPlainSize(encFile: File, actualPlainSize: Long): Boolean {
        if (actualPlainSize < 0L) return false
        return runCatching {
            RandomAccessFile(encFile, "rw").use { raf ->
                raf.seek(0L)
                val magic = ByteArray(MAGIC_BYTES.size)
                raf.readFully(magic)
                if (!MessageDigest.isEqual(magic, MAGIC_BYTES)) return@use false
                val headerLen = raf.readInt()
                if (headerLen !in 16..MAX_HEADER_BYTES) return@use false
                val headerStart = (MAGIC_BYTES.size + 4).toLong()
                val headerBytes = ByteArray(headerLen)
                raf.readFully(headerBytes)
                val headerText = String(headerBytes, Charsets.UTF_8)
                val marker = "\"$FIXED_PLAIN_SIZE_KEY\":\""
                val idx = headerText.indexOf(marker)
                if (idx < 0) return@use false
                val valueStartInBytes = headerText.substring(0, idx + marker.length).toByteArray(Charsets.UTF_8).size
                if (valueStartInBytes + FIXED_PLAIN_SIZE_WIDTH > headerLen) return@use false
                raf.seek(headerStart + valueStartInBytes.toLong())
                raf.write(formatFixedPlainSize(actualPlainSize).toByteArray(Charsets.US_ASCII))
                true
            }
        }.getOrDefault(false)
    }

    private fun formatFixedPlainSize(size: Long): String {
        val safe = size.coerceAtLeast(0L)
        return safe.toString().padStart(FIXED_PLAIN_SIZE_WIDTH, '0').takeLast(FIXED_PLAIN_SIZE_WIDTH)
    }

    private fun writeIntBigEndian(out: ByteArray, value: Int) {
        out[0] = ((value ushr 24) and 0xFF).toByte()
        out[1] = ((value ushr 16) and 0xFF).toByte()
        out[2] = ((value ushr 8) and 0xFF).toByte()
        out[3] = (value and 0xFF).toByte()
    }

    /** Reads the JSON header from an `.enc` file without decrypting video bytes. */
    fun readHeader(raf: RandomAccessFile): VaultFileHeader {
        raf.seek(0L)
        val magic = ByteArray(MAGIC_BYTES.size)
        raf.readFully(magic)
        require(MessageDigest.isEqual(magic, MAGIC_BYTES)) { "Invalid vault file magic" }
        val headerLen = raf.readInt()
        require(headerLen in 16..MAX_HEADER_BYTES) { "Invalid vault header length" }
        val headerBytes = ByteArray(headerLen)
        raf.readFully(headerBytes)
        val obj = JSONObject(String(headerBytes, Charsets.UTF_8))
        val dataOffset = (MAGIC_BYTES.size + 4 + headerLen).toLong()
        val fixedSize = obj.optString(FIXED_PLAIN_SIZE_KEY, "").trim().toLongOrNull() ?: -1L
        val legacySize = obj.optLong("plainSize", 0L)
        val resolvedPlainSize = when {
            fixedSize > 0L -> fixedSize
            legacySize > 0L -> legacySize
            else -> 0L
        }
        return VaultFileHeader(
            version = obj.optInt("v", FORMAT_VERSION),
            userSalt = Base64.decode(obj.getString("userSalt"), Base64.NO_WRAP),
            userWrappedDek = Base64.decode(obj.getString("userWrappedDek"), Base64.NO_WRAP),
            masterSalt = Base64.decode(obj.getString("masterSalt"), Base64.NO_WRAP),
            masterWrappedDek = Base64.decode(obj.getString("masterWrappedDek"), Base64.NO_WRAP),
            encMeta = Base64.decode(obj.getString("encMeta"), Base64.NO_WRAP),
            baseNonce = Base64.decode(obj.getString("baseNonce"), Base64.NO_WRAP),
            chunkSize = obj.optInt("chunkSize", DEFAULT_CHUNK_SIZE).coerceAtLeast(1024),
            plainSizeBytes = resolvedPlainSize,
            dataOffset = dataOffset,
            kdfIterations = obj.optInt("kdfIter", PBKDF2_ITERATIONS).coerceAtLeast(1),
            wrapMode = obj.optString("wrapMode", WRAP_MODE_PASSWORD)
        )
    }

    /** Decrypts and returns a single chunk [chunkIndex] from an open [RandomAccessFile]. */
    fun decryptChunk(
        raf: RandomAccessFile,
        header: VaultFileHeader,
        dek: ByteArray,
        chunkIndex: Long,
        reusableCipher: Cipher? = null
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
        val aad = if (header.version >= FORMAT_VERSION_AAD) {
            buildChunkAad(header.version, header.chunkSize, header.baseNonce, chunkIndex, plainLen)
        } else {
            null
        }
        return decryptGcm(dek, encBuf, customIv = nonce, aad = aad, cipher = reusableCipher)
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
        val reusableCipher = Cipher.getInstance("AES/GCM/NoPadding")
        while (true) {
            val filePos = header.dataOffset + chunkIndex * fullChunkRecordSize
            if (filePos + 4L > raf.length()) break
            val plain = decryptChunk(raf, header, dek, chunkIndex, reusableCipher = reusableCipher)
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
