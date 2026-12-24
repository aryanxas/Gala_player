package com.example.data.youtube

import android.net.Uri
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request as OkHttpRequest
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

/**
 * OkHttp-backed [Downloader] implementation for NewPipeExtractor.
 * Preserves request headers, POST bodies, redirects, and HTTP 429 ReCaptcha detection.
 *
 * When a user opts into YouTube sign-in via [YouTubeSessionStore], attaches scoped `.youtube.com`
 * session cookies (HTTPS only), `X-Goog-Visitor-Id`, and `SAPISIDHASH` authorization on outgoing
 * YouTube requests. Automatically invalidates cached PoToken data on HTTP 403 or `LOGIN_REQUIRED`.
 */
internal class NewPipeOkHttpDownloader(
    private val client: OkHttpClient,
    private val onAuthOrTokenInvalidated: () -> Unit = {}
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()
        val parsedUri = runCatching { Uri.parse(url) }.getOrNull()
        val isHttps = parsedUri?.scheme.equals("https", ignoreCase = true)
        val host = parsedUri?.host
        val isYouTube = isHttps && YouTubeSessionStore.isYouTubeHost(host)
        val isYouTubeAuthOrigin = isHttps && YouTubeSessionStore.isYouTubeAuthOriginHost(host)

        val contentType = headers.entries
            .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
            ?.value
            ?.firstOrNull()
            ?.toMediaTypeOrNull()

        val requestBody = when {
            dataToSend != null -> dataToSend.toRequestBody(contentType)
            httpMethod.equals("POST", ignoreCase = true) -> ByteArray(0).toRequestBody(contentType)
            else -> null
        }

        val builder = OkHttpRequest.Builder()
            .url(url)
            .method(httpMethod, requestBody)

        var hasUserAgent = false
        var existingCookieHeader: String? = null
        var hasVisitorId = false
        var hasAuthorization = false
        var hasOrigin = false

        for ((headerName, values) in headers) {
            if (values.isEmpty()) continue
            when {
                headerName.equals("User-Agent", ignoreCase = true) -> hasUserAgent = true
                headerName.equals("Cookie", ignoreCase = true) -> {
                    existingCookieHeader = values.joinToString("; ")
                    continue
                }
                headerName.equals("X-Goog-Visitor-Id", ignoreCase = true) -> hasVisitorId = true
                headerName.equals("Authorization", ignoreCase = true) -> hasAuthorization = true
                headerName.equals("Origin", ignoreCase = true) -> hasOrigin = true
            }
            builder.removeHeader(headerName)
            for (value in values) {
                builder.addHeader(headerName, value)
            }
        }

        if (!hasUserAgent) {
            builder.header("User-Agent", DEFAULT_USER_AGENT)
        }

        if (isYouTube) {
            val storedCookies = YouTubeSessionStore.getCookieHeader()
            val mergedCookies = YouTubeSessionStore.mergeCookieHeaders(existingCookieHeader, storedCookies)
            if (mergedCookies.isNotBlank()) {
                builder.header("Cookie", mergedCookies)
            }

            if (!hasVisitorId) {
                YouTubeSessionStore.getVisitorData()?.let { visitor ->
                    builder.header("X-Goog-Visitor-Id", visitor)
                }
            }

            if (isYouTubeAuthOrigin && !storedCookies.isNullOrBlank()) {
                val origin = if (host.equals("music.youtube.com", ignoreCase = true)) {
                    "https://music.youtube.com"
                } else {
                    "https://www.youtube.com"
                }
                if (!hasOrigin) {
                    builder.header("Origin", origin)
                }
                if (!hasAuthorization) {
                    YouTubeSessionStore.getSapisid()?.let { sapisid ->
                        runCatching {
                            builder.header(
                                "Authorization",
                                YouTubeSessionStore.computeSapisidHash(sapisid, origin)
                            )
                            builder.header("X-Goog-AuthUser", "0")
                        }
                    }
                }
            }
        } else if (!existingCookieHeader.isNullOrBlank()) {
            builder.header("Cookie", existingCookieHeader)
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                if (isYouTube) onAuthOrTokenInvalidated()
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val bodyString = resp.body?.string().orEmpty()
            if (isYouTube && (resp.code == 403 || containsLoginRequiredMarker(url, bodyString))) {
                onAuthOrTokenInvalidated()
            }
            val responseHeaders = HashMap<String, List<String>>(resp.headers.size)
            for (name in resp.headers.names()) {
                responseHeaders[name] = resp.headers.values(name)
            }
            return Response(
                resp.code,
                resp.message,
                responseHeaders,
                bodyString,
                resp.request.url.toString()
            )
        }
    }

    private fun containsLoginRequiredMarker(url: String, body: String): Boolean {
        if (!url.contains("/youtubei/v1/player", ignoreCase = true)) return false
        return body.contains("\"LOGIN_REQUIRED\"") ||
            body.contains("Sign in to confirm you're not a bot", ignoreCase = true)
    }

    companion object {
        // NewPipeExtractor v0.27.1 issues its InnerTube player request using the WEB client,
        // which expects a desktop Chrome User-Agent. A mobile or Firefox UA mismatch is a common
        // trigger for bot/LOGIN_REQUIRED responses and broken client version negotiation.
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
