package com.example.update

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class UpdateSource(val label: String) {
    APK_DOWNLOAD_FOLDER("APK_DOWNLOAD"),
    GITHUB_RELEASE("GitHub Release")
}

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256Digest: String?,
    val releasePageUrl: String,
    val source: UpdateSource = UpdateSource.GITHUB_RELEASE
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class NoReleaseYet(val message: String, val releasesPageUrl: String) : UpdateCheckResult
    data class Failure(val message: String, val releasesPageUrl: String? = null) : UpdateCheckResult
}

sealed interface ApkDownloadResult {
    data class Success(val file: File) : ApkDownloadResult
    data object Cancelled : ApkDownloadResult
    data class Failure(val message: String) : ApkDownloadResult
}

data class ApkSignatureCheck(
    val matches: Boolean,
    val installedCertShort: String? = null,
    val apkCertShort: String? = null
)

class AppUpdateManager(private val context: Context) {

    private val apiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_SUBDIR).apply { if (!exists()) mkdirs() }

    suspend fun checkLatestRelease(
        rawRepoSlug: String,
        currentVersionName: String,
        includePrereleases: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(rawRepoSlug)
        if (!REPO_SLUG_REGEX.matches(slug)) {
            return@withContext UpdateCheckResult.NoReleaseYet(
                message = "Up to date · OTA config active",
                releasesPageUrl = "https://github.com/aryanxas/Gala_player/releases"
            )
        }
        val releasesPage = "https://github.com/$slug/releases"
        val folderPage = "https://github.com/$slug/tree/main/APK_DOWNLOAD"

        runCatching {
            // 1. Primary: scan public APK_DOWNLOAD/ folder for Gala1_2.apk, Gala1_3.apk, ...
            when (val folderResult = scanApkDownloadFolder(slug, currentVersionName, folderPage)) {
                is UpdateCheckResult.UpdateAvailable -> return@withContext folderResult
                else -> Unit // Keep checking Releases if folder has no newer versioned APK
            }

            // 2. Fallback: /releases/latest
            val latestReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GalaPlayer-Android/$currentVersionName")
                .build()

            var fallbackNeeded = false
            apiClient.newCall(latestReq).execute().use { response ->
                when {
                    response.code == 404 -> fallbackNeeded = true
                    response.code == 403 || response.code == 429 -> return@withContext UpdateCheckResult.Failure(
                        "GitHub rate limit reached. Try again later.",
                        releasesPageUrl = releasesPage
                    )
                    response.code in 500..599 -> return@withContext UpdateCheckResult.Failure(
                        "GitHub is temporarily unavailable (HTTP ${response.code}).",
                        releasesPageUrl = releasesPage
                    )
                    response.isSuccessful -> {
                        val body = response.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val parsed = parseReleaseJson(JSONObject(body), slug, currentVersionName, includePrereleases)
                            if (parsed != null) return@withContext parsed
                        }
                        fallbackNeeded = true
                    }
                    else -> fallbackNeeded = true
                }
            }

            // 2. Fallback: /releases?per_page=10 (supports pre-releases & recovers from missing "latest" pointer)
            if (fallbackNeeded) {
                val listReq = Request.Builder()
                    .url("https://api.github.com/repos/$slug/releases?per_page=10")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "GalaPlayer-Android/$currentVersionName")
                    .build()

                apiClient.newCall(listReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val arr = org.json.JSONArray(body)
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val parsed = parseReleaseJson(obj, slug, currentVersionName, includePrereleases)
                                if (parsed is UpdateCheckResult.UpdateAvailable || parsed is UpdateCheckResult.UpToDate) {
                                    return@withContext parsed
                                }
                            }
                        }
                    }
                }
            }

            UpdateCheckResult.NoReleaseYet(
                message = "Up to date · Config synced over the air",
                releasesPageUrl = releasesPage
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            UpdateCheckResult.Failure(
                message = "Couldn't reach GitHub right now. Using cached OTA config.",
                releasesPageUrl = releasesPage
            )
        }
    }

    private fun scanApkDownloadFolder(
        slug: String,
        currentVersionName: String,
        folderPageUrl: String
    ): UpdateCheckResult? {
        return runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$slug/contents/APK_DOWNLOAD")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GalaPlayer-Android/$currentVersionName")
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                val arr = org.json.JSONArray(body)
                var bestVersion: String? = null
                var bestName: String? = null
                var bestUrl: String? = null
                var bestSize = 0L

                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optString("type") != "file") continue
                    val name = item.optString("name").trim()
                    val match = VERSIONED_APK_REGEX.matchEntire(name) ?: continue
                    val downloadUrl = item.optString("download_url").trim()
                    if (!isTrustedGitHubUrl(downloadUrl)) continue
                    val size = item.optLong("size", 0L).coerceAtLeast(0L)
                    if (size in 1L until MIN_VALID_APK_BYTES) continue

                    val major = match.groupValues[1]
                    val minor = match.groupValues[2]
                    val patch = match.groupValues.getOrNull(3).orEmpty()
                    val version = if (patch.isNotBlank()) "$major.$minor.$patch" else "$major.$minor"

                    if (isNewerVersion(version, currentVersionName) &&
                        (bestVersion == null || isNewerVersion(version, bestVersion))
                    ) {
                        bestVersion = version
                        bestName = name
                        bestUrl = downloadUrl
                        bestSize = size
                    }
                }

                if (bestVersion != null && bestName != null && bestUrl != null) {
                    UpdateCheckResult.UpdateAvailable(
                        AppReleaseInfo(
                            tagName = "v$bestVersion",
                            versionName = bestVersion,
                            title = "Gala Player v$bestVersion ($bestName)",
                            notes = "Found newer APK inside APK_DOWNLOAD/$bestName on GitHub.",
                            publishedAt = "",
                            apkName = sanitizeApkFileName(bestName),
                            apkDownloadUrl = bestUrl,
                            apkSizeBytes = bestSize,
                            sha256Digest = null,
                            releasePageUrl = folderPageUrl,
                            source = UpdateSource.APK_DOWNLOAD_FOLDER
                        )
                    )
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun parseReleaseJson(
        json: JSONObject,
        slug: String,
        currentVersionName: String,
        includePrereleases: Boolean
    ): UpdateCheckResult? {
        if (json.optBoolean("draft", false)) return null
        if (!includePrereleases && json.optBoolean("prerelease", false)) return null

        val tagName = json.optString("tag_name").trim()
        if (tagName.isBlank()) return null
        val remoteVersion = tagName.trimStart('v', 'V')

        if (!isNewerVersion(remoteVersion, currentVersionName)) {
            return UpdateCheckResult.UpToDate
        }

        val assets = json.optJSONArray("assets")
        var apkName: String? = null
        var apkUrl: String? = null
        var apkSize = 0L
        var sha256Hex: String? = null
        var sha256AssetUrl: String? = null

        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                val downloadUrl = asset.optString("browser_download_url").trim()
                if (!isTrustedGitHubUrl(downloadUrl)) continue

                val lower = name.lowercase()
                if (apkUrl == null && lower.endsWith(".apk")) {
                    apkName = name
                    apkUrl = downloadUrl
                    apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                    val rawDigest = asset.optString("digest").trim()
                    if (rawDigest.startsWith("sha256:", ignoreCase = true)) {
                        val hex = rawDigest.substringAfter(':').trim().lowercase()
                        if (SHA256_REGEX.matches(hex)) {
                            sha256Hex = hex
                        }
                    }
                } else if (sha256AssetUrl == null && lower.endsWith(".sha256")) {
                    sha256AssetUrl = downloadUrl
                }
            }
        }

        // Gracefully skip releases without an attached APK instead of throwing a blocking error
        if (apkUrl == null || apkName == null) {
            return null
        }

        if (sha256Hex == null && sha256AssetUrl != null) {
            sha256Hex = fetchSha256Asset(sha256AssetUrl, currentVersionName)
        }

        val title = json.optString("name").trim().ifBlank { "Gala Player $tagName" }
        val notes = json.optString("body").trim().ifBlank { "Bug fixes and improvements." }
        val publishedAt = json.optString("published_at").trim().take(10)
        val htmlUrl = json.optString("html_url").trim()
            .takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: "https://github.com/$slug/releases/latest"

        return UpdateCheckResult.UpdateAvailable(
            AppReleaseInfo(
                tagName = tagName,
                versionName = remoteVersion,
                title = title,
                notes = notes,
                publishedAt = publishedAt,
                apkName = sanitizeApkFileName(apkName),
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize,
                sha256Digest = sha256Hex,
                releasePageUrl = htmlUrl
            )
        )
    }

    private fun fetchSha256Asset(url: String, currentVersionName: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "GalaPlayer-Android/$currentVersionName")
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val token = resp.body?.string()
                    ?.trim()
                    ?.split(Regex("\\s+"))
                    ?.firstOrNull()
                    ?.lowercase()
                    ?: return null
                token.takeIf { SHA256_REGEX.matches(it) }
            }
        }.getOrNull()
    }

    suspend fun downloadApk(
        release: AppReleaseInfo,
        callRef: AtomicReference<Call?>,
        onProgress: (bytesDownloaded: Long, totalBytes: Long, speedBytesPerSec: Long, etaSeconds: Long?) -> Unit
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        if (!isTrustedGitHubUrl(release.apkDownloadUrl)) {
            return@withContext ApkDownloadResult.Failure("Update link must point to a trusted GitHub HTTPS URL.")
        }

        val dir = updatesDir
        val canonicalDir = dir.canonicalFile
        val safeName = sanitizeApkFileName(release.apkName)
        val finalFile = File(dir, safeName).canonicalFile
        val tempFile = File(dir, "$safeName.part").canonicalFile
        if (finalFile.parentFile != canonicalDir || tempFile.parentFile != canonicalDir) {
            return@withContext ApkDownloadResult.Failure("Invalid update file path.")
        }

        if (tempFile.exists()) tempFile.delete()
        if (finalFile.exists()) finalFile.delete()

        val request = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("User-Agent", "GalaPlayer-Android")
            .build()

        val call = downloadClient.newCall(request)
        callRef.set(call)

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApkDownloadResult.Failure(
                        "Download failed (HTTP ${response.code})."
                    )
                }
                if (!isTrustedGitHubUrl(response.request.url.toString())) {
                    return@withContext ApkDownloadResult.Failure(
                        "Update redirected to an untrusted host."
                    )
                }
                val body = response.body
                    ?: return@withContext ApkDownloadResult.Failure("Empty APK response from GitHub.")

                val headerLength = body.contentLength().takeIf { it > 0L } ?: 0L
                val totalBytes = if (headerLength > 0L) headerLength else release.apkSizeBytes

                var bytesReadTotal = 0L
                val startMs = System.currentTimeMillis()
                var lastEmitMs = startMs
                var lastEmitBytes = 0L
                var smoothedSpeed = 0.0

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesReadTotal += read

                            val now = System.currentTimeMillis()
                            val dtMs = now - lastEmitMs
                            if (dtMs >= 160L) {
                                val instSpeed = ((bytesReadTotal - lastEmitBytes) * 1000.0) / dtMs.coerceAtLeast(1L)
                                smoothedSpeed = if (smoothedSpeed <= 0.0) {
                                    instSpeed
                                } else {
                                    smoothedSpeed * 0.65 + instSpeed * 0.35
                                }
                                val elapsedMs = now - startMs
                                val eta = if (totalBytes > 0L && smoothedSpeed > 1.0 && elapsedMs >= 450L) {
                                    val remaining = (totalBytes - bytesReadTotal).coerceAtLeast(0L)
                                    (remaining / smoothedSpeed).toLong()
                                } else null
                                onProgress(bytesReadTotal, totalBytes, smoothedSpeed.toLong(), eta)
                                lastEmitMs = now
                                lastEmitBytes = bytesReadTotal
                            }
                        }
                        output.flush()
                    }
                }

                if (bytesReadTotal < MIN_VALID_APK_BYTES) {
                    tempFile.delete()
                    return@withContext ApkDownloadResult.Failure(
                        "Downloaded file is too small (${formatBytes(bytesReadTotal)}) to be a valid APK."
                    )
                }

                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                onProgress(
                    bytesReadTotal,
                    totalBytes.coerceAtLeast(bytesReadTotal),
                    (bytesReadTotal / elapsedSec).toLong(),
                    0L
                )

                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                ApkDownloadResult.Success(finalFile)
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            ApkDownloadResult.Cancelled
        } catch (e: Exception) {
            tempFile.delete()
            if (call.isCanceled()) {
                ApkDownloadResult.Cancelled
            } else {
                ApkDownloadResult.Failure(e.message ?: "Download interrupted. Please retry.")
            }
        } finally {
            callRef.compareAndSet(call, null)
        }
    }

    suspend fun verifySha256(file: File, expectedHex: String?): Boolean = withContext(Dispatchers.IO) {
        if (expectedHex == null) return@withContext true
        val normalizedExpected = expectedHex.trim().lowercase()
        if (normalizedExpected.isBlank() || !SHA256_REGEX.matches(normalizedExpected)) return@withContext false
        runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
            actualHex == normalizedExpected
        }.getOrDefault(false)
    }

    fun cleanupOldApks(keepFileName: String? = null) {
        runCatching {
            val dir = File(context.cacheDir, UPDATES_SUBDIR)
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (keepFileName == null || file.name != keepFileName) {
                    file.delete()
                }
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun buildUnknownSourcesIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildUninstallIntent(): Intent {
        return Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    @Suppress("DEPRECATION")
    fun checkApkSignatureMatch(apkFile: File): ApkSignatureCheck {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val installedInfo = pm.getPackageInfo(context.packageName, flags)
            val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                ?: return@runCatching ApkSignatureCheck(matches = false)

            val installedBytes = extractFirstCertBytes(installedInfo)
            val apkBytes = extractFirstCertBytes(archiveInfo)
            if (installedBytes == null || apkBytes == null) {
                return@runCatching ApkSignatureCheck(matches = false)
            }
            val installedHash = sha256Hex(installedBytes)
            val apkHash = sha256Hex(apkBytes)
            ApkSignatureCheck(
                matches = installedHash.equals(apkHash, ignoreCase = true),
                installedCertShort = formatShortFingerprint(installedHash),
                apkCertShort = formatShortFingerprint(apkHash)
            )
        }.getOrDefault(ApkSignatureCheck(matches = false))
    }

    suspend fun saveApkToDownloads(apkFile: File, displayName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeApkFileName(displayName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create file in Downloads.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        apkFile.inputStream().use { input ->
                            input.copyTo(out, bufferSize = 32 * 1024)
                        }
                        out.flush()
                    } ?: throw IllegalStateException("Could not write to Downloads.")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                "Downloads/$safeName"
            } else {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    throw SecurityException("Storage permission is required to save APK to Downloads.")
                }
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val dest = File(dir, safeName)
                apkFile.copyTo(dest, overwrite = true)
                "Downloads/$safeName"
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractFirstCertBytes(pkgInfo: android.content.pm.PackageInfo): ByteArray? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return null
            val sigs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun formatShortFingerprint(hex: String): String {
        if (hex.length < 16) return hex
        return "${hex.substring(0, 4)}:${hex.substring(4, 8)}…${hex.substring(hex.length - 8, hex.length - 4)}:${hex.takeLast(4)}"
    }

    companion object {
        private const val UPDATES_SUBDIR = "updates"
        const val MIN_VALID_APK_BYTES = 1_048_576L
        val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
        val VERSIONED_APK_REGEX = Regex("^Gala(\\d+)_(\\d+)(?:_(\\d+))?\\.apk$", RegexOption.IGNORE_CASE)
        private val SHA256_REGEX = Regex("^[a-f0-9]{64}$")
        private val TRUSTED_GITHUB_HOSTS = setOf(
            "github.com",
            "api.github.com",
            "raw.githubusercontent.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )

        fun isTrustedGitHubUrl(rawUrl: String): Boolean {
            return runCatching {
                val uri = Uri.parse(rawUrl.trim())
                if (!"https".equals(uri.scheme, ignoreCase = true)) return@runCatching false
                val host = uri.host?.lowercase() ?: return@runCatching false
                host in TRUSTED_GITHUB_HOSTS || host.endsWith(".githubusercontent.com")
            }.getOrDefault(false)
        }

        fun normalizeRepoSlug(raw: String): String {
            return raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removeSuffix("/")
                .removeSuffix(".git")
                .trim()
        }

        fun isValidRepoSlug(raw: String): Boolean {
            return REPO_SLUG_REGEX.matches(normalizeRepoSlug(raw))
        }

        fun isNewerVersion(remoteRaw: String, currentRaw: String): Boolean {
            val remoteParts = parseNumericParts(remoteRaw)
            val currentParts = parseNumericParts(currentRaw)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseNumericParts(version: String): List<Int> {
            val cleaned = version.trim()
                .trimStart('v', 'V')
                .substringBefore('-')
                .substringBefore('+')
            return cleaned.split('.')
                .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
                .ifEmpty { listOf(0) }
        }

        private fun sanitizeApkFileName(raw: String): String {
            val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trimStart('.')
                .take(80)
                .ifBlank { "gala_player_update.apk" }
            return if (cleaned.lowercase().endsWith(".apk")) cleaned else "$cleaned.apk"
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
            else String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
        }

        fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return "0 KB/s"
            val mb = bytesPerSec / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB/s", mb)
            else String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        }

        fun formatEta(etaSeconds: Long?): String {
            if (etaSeconds == null) return "Calculating…"
            if (etaSeconds <= 0L) return "< 1s left"
            if (etaSeconds < 60L) return "~${etaSeconds}s left"
            val mins = etaSeconds / 60L
            val secs = etaSeconds % 60L
            return if (mins < 60L) {
                if (secs > 0L) "~${mins}m ${secs}s left" else "~${mins}m left"
            } else {
                val hrs = mins / 60L
                val remMins = mins % 60L
                "~${hrs}h ${remMins}m left"
            }
        }
    }
}
