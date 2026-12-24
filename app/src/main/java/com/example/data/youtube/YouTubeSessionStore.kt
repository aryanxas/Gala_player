package com.example.data.youtube

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted local store for optional YouTube session cookies and cached Web client PoToken data.
 * Uses an Android Keystore AES-256-GCM key so session cookies are encrypted at rest with zero
 * third-party dependencies. Never logs cookie or token values.
 */
object YouTubeSessionStore {

    data class CachedPoToken(
        val visitorData: String,
        val poToken: String,
        val videoId: String,
        val createdAtMs: Long
    )

    private const val PREFS_NAME = "gala_youtube_session_secure"
    private const val KEY_ALIAS = "gala_yt_session_aes_gcm_v1"
    private const val KEY_COOKIES = "enc_yt_cookies"
    private const val KEY_VISITOR_DATA = "enc_yt_visitor_data"
    private const val KEY_PO_TOKEN = "enc_yt_po_token"
    private const val KEY_PO_VIDEO_ID = "enc_yt_po_video_id"
    private const val KEY_PO_TIMESTAMP = "yt_po_timestamp_ms"
    private const val KEY_FIRST_LAUNCH_PROMPT_SEEN = "yt_first_launch_prompt_seen"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val PO_TOKEN_TTL_MS = 6 * 60 * 60 * 1000L // 6 hours

    private val AUTH_COOKIE_NAMES = setOf(
        "SID",
        "HSID",
        "SSID",
        "APISID",
        "SAPISID",
        "__Secure-1PSID",
        "__Secure-3PSID",
        "__Secure-1PAPISID",
        "__Secure-3PAPISID",
        "LOGIN_INFO"
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var cachedCookies: String? = null

    @Volatile
    private var cachedPoToken: CachedPoToken? = null

    private val _isSignedIn = MutableStateFlow(false)
    val isSignedIn: StateFlow<Boolean> = _isSignedIn.asStateFlow()

    private val lock = Any()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(lock) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val loadedCookies = sp.getString(KEY_COOKIES, null)?.let(::decrypt)
            cachedCookies = loadedCookies?.takeIf { hasAuthCookie(it) }
            _isSignedIn.value = !cachedCookies.isNullOrBlank()

            val vData = sp.getString(KEY_VISITOR_DATA, null)?.let(::decrypt).orEmpty()
            val po = sp.getString(KEY_PO_TOKEN, null)?.let(::decrypt).orEmpty()
            val vid = sp.getString(KEY_PO_VIDEO_ID, "").orEmpty()
            val ts = sp.getLong(KEY_PO_TIMESTAMP, 0L)
            if (vData.isNotBlank() && ts > 0L && (System.currentTimeMillis() - ts) < PO_TOKEN_TTL_MS) {
                cachedPoToken = CachedPoToken(
                    visitorData = vData,
                    poToken = po,
                    videoId = vid,
                    createdAtMs = ts
                )
            }
        }
    }

    fun hasAuthCookie(cookieHeader: String?): Boolean {
        if (cookieHeader.isNullOrBlank()) return false
        return parseCookieMap(cookieHeader).keys.any { it in AUTH_COOKIE_NAMES }
    }

    fun getCookieHeader(): String? = getLiveYouTubeCookies() ?: cachedCookies?.takeIf { it.isNotBlank() }

    /**
     * Reads live session cookies directly from Android's WebView CookieManager across YouTube
     * domains and merges them with the encrypted in-memory cache so NewPipeExtractor always
     * receives freshly issued or redirected auth cookies.
     */
    fun getLiveYouTubeCookies(): String? {
        val cmCookies = runCatching {
            val cm = CookieManager.getInstance()
            val urls = listOf(
                "https://www.youtube.com",
                "https://m.youtube.com",
                "https://music.youtube.com",
                "https://youtube.com"
            )
            var merged = ""
            for (u in urls) {
                val c = cm.getCookie(u).orEmpty()
                if (c.isNotBlank()) {
                    merged = mergeCookieHeaders(merged, c)
                }
            }
            merged
        }.getOrDefault("")

        val stored = cachedCookies.orEmpty()
        val combined = mergeCookieHeaders(stored, cmCookies)
        if (combined.isBlank()) return null
        if (cmCookies.isNotBlank() && hasAuthCookie(combined) && combined != stored) {
            saveCookies(combined)
        }
        return combined
    }

    fun getSapisid(): String? {
        val raw = cachedCookies ?: return null
        val map = parseCookieMap(raw)
        return map["__Secure-3PAPISID"]
            ?: map["SAPISID"]
            ?: map["__Secure-1PAPISID"]
    }

    fun saveCookies(rawCookieHeader: String) {
        val normalized = normalizeCookieHeader(rawCookieHeader)
        if (normalized.isBlank() || !hasAuthCookie(normalized)) return
        synchronized(lock) {
            cachedCookies = normalized
            _isSignedIn.value = true
            val encrypted = encrypt(normalized)
            if (encrypted != null) {
                prefs?.edit()
                    ?.putString(KEY_COOKIES, encrypted)
                    ?.putBoolean(KEY_FIRST_LAUNCH_PROMPT_SEEN, true)
                    ?.apply()
            } else {
                prefs?.edit()?.putBoolean(KEY_FIRST_LAUNCH_PROMPT_SEEN, true)?.apply()
            }
        }
    }

    fun hasSeenFirstLaunchSignInPrompt(): Boolean =
        prefs?.getBoolean(KEY_FIRST_LAUNCH_PROMPT_SEEN, false) ?: false

    fun markFirstLaunchSignInPromptSeen() {
        prefs?.edit()?.putBoolean(KEY_FIRST_LAUNCH_PROMPT_SEEN, true)?.apply()
    }

    fun clearCookiesAndSession() {
        synchronized(lock) {
            cachedCookies = null
            cachedPoToken = null
            _isSignedIn.value = false
            prefs?.edit()
                ?.remove(KEY_COOKIES)
                ?.remove(KEY_VISITOR_DATA)
                ?.remove(KEY_PO_TOKEN)
                ?.remove(KEY_PO_VIDEO_ID)
                ?.remove(KEY_PO_TIMESTAMP)
                ?.apply()
        }
        runCatching {
            val cm = CookieManager.getInstance()
            val domains = listOf(
                "https://www.youtube.com",
                "https://m.youtube.com",
                "https://music.youtube.com",
                "https://accounts.google.com",
                "https://youtube.com"
            )
            for (url in domains) {
                val existing = cm.getCookie(url).orEmpty()
                if (existing.isBlank()) continue
                for (pair in existing.split(";")) {
                    val name = pair.substringBefore("=").trim()
                    if (name.isBlank()) continue
                    cm.setCookie(url, "$name=; Max-Age=0; Path=/; Secure")
                }
            }
            cm.flush()
        }
    }

    fun getPoTokenCache(): CachedPoToken? {
        val current = cachedPoToken ?: return null
        return if ((System.currentTimeMillis() - current.createdAtMs) < PO_TOKEN_TTL_MS) {
            current
        } else {
            invalidatePoTokenCache()
            null
        }
    }

    fun getVisitorData(): String? = getPoTokenCache()?.visitorData?.takeIf { it.isNotBlank() }

    fun savePoTokenCache(visitorData: String, poToken: String, videoId: String) {
        val cleanVisitor = visitorData.trim()
        val cleanPo = poToken.trim()
        if (cleanVisitor.isBlank() && cleanPo.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            cachedPoToken = CachedPoToken(
                visitorData = cleanVisitor,
                poToken = cleanPo,
                videoId = videoId,
                createdAtMs = now
            )
            val editor = prefs?.edit() ?: return
            if (cleanVisitor.isNotBlank()) {
                encrypt(cleanVisitor)?.let { editor.putString(KEY_VISITOR_DATA, it) }
            }
            if (cleanPo.isNotBlank()) {
                encrypt(cleanPo)?.let { editor.putString(KEY_PO_TOKEN, it) }
            } else {
                editor.remove(KEY_PO_TOKEN)
            }
            editor.putString(KEY_PO_VIDEO_ID, videoId)
            editor.putLong(KEY_PO_TIMESTAMP, now)
            editor.apply()
        }
    }

    fun invalidatePoTokenCache() {
        synchronized(lock) {
            cachedPoToken = null
            prefs?.edit()
                ?.remove(KEY_VISITOR_DATA)
                ?.remove(KEY_PO_TOKEN)
                ?.remove(KEY_PO_VIDEO_ID)
                ?.remove(KEY_PO_TIMESTAMP)
                ?.apply()
        }
    }

    fun mergeCookieHeaders(existing: String?, session: String?): String {
        if (existing.isNullOrBlank()) return session.orEmpty()
        if (session.isNullOrBlank()) return existing
        val merged = LinkedHashMap<String, String>()
        parseCookieMap(existing).forEach { (k, v) -> merged[k] = v }
        parseCookieMap(session).forEach { (k, v) -> merged[k] = v }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun parseCookieMap(raw: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (segment in raw.split(";")) {
            val trimmed = segment.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx <= 0) continue
            val name = trimmed.substring(0, eqIdx).trim()
            val value = trimmed.substring(eqIdx + 1).trim()
            if (name.isNotEmpty() && !name.equals("path", true) && !name.equals("domain", true)) {
                result[name] = value
            }
        }
        return result
    }

    fun normalizeCookieHeader(raw: String): String {
        return parseCookieMap(raw).entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun isYouTubeHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase()
        return lower == "youtube.com" ||
            lower.endsWith(".youtube.com") ||
            lower == "youtu.be" ||
            lower == "googlevideo.com" ||
            lower.endsWith(".googlevideo.com")
    }

    fun isYouTubeAuthOriginHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase()
        return lower == "youtube.com" ||
            lower == "www.youtube.com" ||
            lower == "m.youtube.com" ||
            lower == "music.youtube.com"
    }

    /**
     * Standard YouTube InnerTube SAPISIDHASH authorization header computation for signed-in sessions.
     */
    fun computeSapisidHash(sapisid: String, origin: String = "https://www.youtube.com"): String {
        val timestampSec = System.currentTimeMillis() / 1000L
        val payload = "$timestampSec $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestampSec}_${hex}"
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= GCM_IV_BYTES) return null
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()
}
