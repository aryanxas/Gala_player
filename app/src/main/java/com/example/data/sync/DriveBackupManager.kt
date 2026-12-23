package com.example.data.sync

import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import com.example.data.local.GalaDao
import com.example.data.preferences.AppPreferencesRepository
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class DriveAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val grantedScopes: List<String>,
        val accountEmail: String? = null
    ) : DriveAuthOutcome()

    data class NeedsResolution(val intentSender: IntentSender) : DriveAuthOutcome()
    data class MissingDriveScope(
        val staleToken: String,
        val grantedScopes: List<String>
    ) : DriveAuthOutcome()

    data class Failed(val message: String) : DriveAuthOutcome()
}

data class TokenScopeCheck(
    val hasDriveFileScope: Boolean,
    val scopes: List<String>,
    val errorDetail: String? = null
)

data class DriveUploadResult(
    val fileId: String,
    val timestampMs: Long
)

/**
 * Integrates Google Identity Services AuthorizationClient with Google Drive REST API v3
 * using the explicit `https://www.googleapis.com/auth/drive.file` scope.
 * Also verifies token scopes before upload, revokes stale tokens lacking `drive.file`,
 * and surfaces exact underlying OAuth / Drive API error codes and messages.
 */
class DriveBackupManager(
    private val context: Context,
    private val dao: GalaDao,
    private val preferences: AppPreferencesRepository
) {
    companion object {
        const val TAG = "DriveBackupManager"
        const val DRIVE_FILE_SCOPE_URI = "https://www.googleapis.com/auth/drive.file"
        private const val OAUTH_REVOKE_URL = "https://oauth2.googleapis.com/revoke"
        private const val OAUTH_TOKENINFO_URL = "https://oauth2.googleapis.com/tokeninfo"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    }

    private val driveFileScope = Scope(DRIVE_FILE_SCOPE_URI)

    @Volatile
    private var lastAccessToken: String? = null

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun requestDriveAuthorization(
        forceConsentRetry: Boolean = false
    ): DriveAuthOutcome = withContext(Dispatchers.IO) {
        val prefs = preferences.getOnce()
        if (prefs.offlineMode) {
            return@withContext DriveAuthOutcome.Failed("Offline Mode is active. Turn it off to connect Google Drive.")
        }
        try {
            // Opt out of including unrelated previously granted scopes so Play Services
            // evaluates drive.file explicitly and prompts for Drive consent when missing.
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(driveFileScope))
                .setOptOutIncludingGrantedScopes(true)
                .build()

            Log.d(TAG, "Calling AuthorizationClient.authorize(scope=$DRIVE_FILE_SCOPE_URI, forceConsentRetry=$forceConsentRetry)")
            val result = awaitTask(
                Identity.getAuthorizationClient(context).authorize(request)
            )

            if (result.hasResolution()) {
                val pending = result.pendingIntent?.intentSender
                return@withContext if (pending != null) {
                    Log.d(TAG, "Authorization requires user resolution (PendingIntent).")
                    DriveAuthOutcome.NeedsResolution(pending)
                } else {
                    Log.e(TAG, "Authorization reported hasResolution()=true but pendingIntent was null.")
                    DriveAuthOutcome.Failed("Google authorization required user approval, but no consent dialog IntentSender was returned.")
                }
            }

            evaluateAuthorizationResult(result, allowRevokeRetry = !forceConsentRetry)
        } catch (t: Throwable) {
            val formatted = formatGoogleAuthThrowable(t)
            Log.e(TAG, "AuthorizationClient.authorize failed: $formatted", t)
            DriveAuthOutcome.Failed(formatted)
        }
    }

    suspend fun evaluateAuthorizationResult(
        result: AuthorizationResult,
        allowRevokeRetry: Boolean
    ): DriveAuthOutcome = withContext(Dispatchers.IO) {
        val token = result.accessToken
        val reportedScopes = result.grantedScopes.orEmpty()
        @Suppress("DEPRECATION")
        val accountEmail = runCatching { result.toGoogleSignInAccount()?.email }.getOrNull()

        Log.d(TAG, "AuthorizationResult received: hasToken=${!token.isNullOrBlank()}, reportedScopes=$reportedScopes, email=$accountEmail")

        if (token.isNullOrBlank()) {
            val sha1 = getSigningSha1Fingerprint() ?: "unavailable"
            return@withContext DriveAuthOutcome.Failed(
                "No access token returned by Google AuthorizationClient (grantedScopes=$reportedScopes). Verify Android OAuth client for ${context.packageName} (SHA-1: $sha1) in Google Cloud Console."
            )
        }

        // 1. Check scopes directly reported by Play Services
        val reportedHasDrive = reportedScopes.any { it.equals(DRIVE_FILE_SCOPE_URI, ignoreCase = true) }

        // 2. Verify the actual access token scopes via OAuth2 tokeninfo endpoint
        val tokenCheck = verifyAccessTokenScopes(token)
        val mergedScopes = (reportedScopes + tokenCheck.scopes).distinct()
        val hasDriveScope = tokenCheck.hasDriveFileScope || (tokenCheck.errorDetail != null && reportedHasDrive)

        if (tokenCheck.errorDetail != null) {
            Log.w(TAG, "tokeninfo check returned warning (falling back to reportedScopes=$reportedScopes): ${tokenCheck.errorDetail}")
        }

        if (!hasDriveScope) {
            Log.w(TAG, "Access token is missing $DRIVE_FILE_SCOPE_URI (scopes=$mergedScopes, allowRevokeRetry=$allowRevokeRetry)")
            return@withContext if (allowRevokeRetry) {
                DriveAuthOutcome.MissingDriveScope(staleToken = token, grantedScopes = mergedScopes)
            } else {
                DriveAuthOutcome.Failed(
                    "Google Drive permission was not granted. Returned token only included scopes: ${
                        mergedScopes.ifEmpty { listOf("none") }.joinToString(", ")
                    }."
                )
            }
        }

        lastAccessToken = token
        if (!accountEmail.isNullOrBlank()) {
            val currentPrefs = preferences.getOnce()
            if (currentPrefs.driveAccountEmail != accountEmail) {
                preferences.updateDriveSyncMeta(
                    email = accountEmail,
                    fileId = currentPrefs.driveBackupFileId,
                    timestampMs = currentPrefs.lastDriveBackupMs
                )
            }
        }

        DriveAuthOutcome.Authorized(
            accessToken = token,
            grantedScopes = mergedScopes,
            accountEmail = accountEmail
        )
    }

    suspend fun verifyAccessTokenScopes(accessToken: String): TokenScopeCheck = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(accessToken, "UTF-8")
            val request = Request.Builder()
                .url("$OAUTH_TOKENINFO_URL?access_token=$encoded")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = parseOAuthErrorBody(response.code, body)
                    return@withContext TokenScopeCheck(
                        hasDriveFileScope = false,
                        scopes = emptyList(),
                        errorDetail = err
                    )
                }
                val json = JSONObject(body)
                val scopes = json.optString("scope")
                    .split(Regex("\\s+"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val hasDrive = scopes.any { it.equals(DRIVE_FILE_SCOPE_URI, ignoreCase = true) }
                Log.d(TAG, "tokeninfo verified scopes=$scopes, hasDriveFile=$hasDrive")
                TokenScopeCheck(
                    hasDriveFileScope = hasDrive,
                    scopes = scopes
                )
            }
        } catch (t: Throwable) {
            TokenScopeCheck(
                hasDriveFileScope = false,
                scopes = emptyList(),
                errorDetail = t.localizedMessage ?: t.javaClass.simpleName
            )
        }
    }

    /**
     * Clears the locally cached OAuth token and revokes it at Google's OAuth2 endpoint
     * so the next authorize() call forces the Drive permission consent screen to appear.
     */
    suspend fun clearAndRevokeToken(accessToken: String?) = withContext(Dispatchers.IO) {
        val tokenToClear = accessToken?.takeIf { it.isNotBlank() } ?: lastAccessToken
        if (tokenToClear.isNullOrBlank()) return@withContext

        runCatching {
            @Suppress("DEPRECATION")
            GoogleAuthUtil.clearToken(context, tokenToClear)
            Log.d(TAG, "Cleared local cached token via GoogleAuthUtil.clearToken")
        }.onFailure { err ->
            Log.w(TAG, "GoogleAuthUtil.clearToken failed: ${err.localizedMessage}")
        }

        runCatching {
            val form = FormBody.Builder()
                .add("token", tokenToClear)
                .build()
            val req = Request.Builder()
                .url(OAUTH_REVOKE_URL)
                .post(form)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                Log.d(TAG, "OAuth token revoke HTTP ${resp.code}")
            }
        }.onFailure { err ->
            Log.w(TAG, "OAuth token revoke request failed: ${err.localizedMessage}")
        }

        if (lastAccessToken == tokenToClear) {
            lastAccessToken = null
        }
    }

    @Suppress("DEPRECATION")
    fun getSigningSha1Fingerprint(): String? {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pkgInfo.signingInfo
                if (info == null) return@runCatching null
                val sigs = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
                sigs?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    }

    fun formatGoogleAuthThrowable(t: Throwable): String {
        return when (t) {
            is ApiException -> {
                val codeName = CommonStatusCodes.getStatusCodeString(t.statusCode)
                val sha1 = getSigningSha1Fingerprint() ?: "unavailable"
                val hint = when (t.statusCode) {
                    CommonStatusCodes.DEVELOPER_ERROR ->
                        " Verify package ${context.packageName} and SHA-1 $sha1 in your Google Cloud Console Android OAuth client."
                    CommonStatusCodes.NETWORK_ERROR ->
                        " Check your internet connection."
                    12500 ->
                        " Check OAuth consent screen, test users, package ${context.packageName}, and SHA-1 $sha1."
                    12501 ->
                        " Authorization canceled by user."
                    else -> ""
                }
                val detail = t.message?.takeIf { it.isNotBlank() } ?: codeName
                "Google Auth error ${t.statusCode} ($codeName): $detail.$hint"
            }
            else -> {
                val name = t.javaClass.simpleName
                val msg = t.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unknown error"
                "Google Drive auth failed ($name): $msg"
            }
        }
    }

    suspend fun buildSnapshotJson(): String = withContext(Dispatchers.IO) {
        val tracks = dao.getAllTracksOnce()
        val lyrics = dao.getAllLyricsOnce()
        val playlists = dao.getAllPlaylistsOnce()
        val crossRefs = dao.getAllPlaylistCrossRefsOnce()
        val presets = dao.getAllEqPresetsOnce()
        val prefs = preferences.getOnce()
        DriveBackupSerializer.encode(tracks, lyrics, playlists, crossRefs, presets, prefs)
    }

    suspend fun backupToDrive(accessToken: String): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferences.getOnce()
            if (prefs.offlineMode) throw IOException("Offline Mode is enabled.")

            // Double-check the token really holds drive.file before attempting upload
            val scopeCheck = verifyAccessTokenScopes(accessToken)
            if (scopeCheck.errorDetail == null && !scopeCheck.hasDriveFileScope) {
                throw IOException(
                    "Access token is missing $DRIVE_FILE_SCOPE_URI (scopes: ${
                        scopeCheck.scopes.ifEmpty { listOf("none") }.joinToString(", ")
                    })."
                )
            }

            val json = buildSnapshotJson()
            var existingId = prefs.driveBackupFileId.takeIf { it.isNotBlank() }
                ?: findBackupFileId(accessToken)

            var responseResult = uploadSnapshot(accessToken, json, existingId)

            // If a previously saved fileId belonged to the old appDataFolder or was deleted in Drive,
            // clear it and retry once as a fresh create under drive.file.
            if (existingId != null && (responseResult.code == 404 || responseResult.code == 403)) {
                Log.w(TAG, "PATCH existing fileId=$existingId returned HTTP ${responseResult.code}; retrying lookup/create under drive.file.")
                existingId = findBackupFileId(accessToken)
                if (existingId == prefs.driveBackupFileId) existingId = null
                responseResult = uploadSnapshot(accessToken, json, existingId)
            }

            if (!responseResult.isSuccessful) {
                val formatted = parseDriveApiError(responseResult.code, responseResult.body)
                Log.e(TAG, "Drive backup upload failed: $formatted")
                throw IOException(formatted)
            }

            val fileId = runCatching { JSONObject(responseResult.body).optString("id") }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: existingId.orEmpty()
            val now = System.currentTimeMillis()
            preferences.updateDriveSyncMeta(
                email = prefs.driveAccountEmail.ifBlank { "Google Drive connected" },
                fileId = fileId,
                timestampMs = now
            )
            Log.d(TAG, "Drive backup uploaded successfully (fileId=$fileId)")
            DriveUploadResult(fileId = fileId, timestampMs = now)
        }
    }

    private data class RawHttpResult(val code: Int, val isSuccessful: Boolean, val body: String)

    private fun uploadSnapshot(
        accessToken: String,
        json: String,
        existingId: String?
    ): RawHttpResult {
        val metadata = JSONObject().apply {
            put("name", DriveBackupSerializer.BACKUP_FILE_NAME)
            put("mimeType", "application/json")
        }.toString()

        val body = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(json.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        val request = if (existingId != null) {
            Request.Builder()
                .url("$DRIVE_UPLOAD_URL/$existingId?uploadType=multipart")
                .header("Authorization", "Bearer $accessToken")
                .patch(body)
                .build()
        } else {
            Request.Builder()
                .url("$DRIVE_UPLOAD_URL?uploadType=multipart")
                .header("Authorization", "Bearer $accessToken")
                .post(body)
                .build()
        }

        return httpClient.newCall(request).execute().use { response ->
            RawHttpResult(
                code = response.code,
                isSuccessful = response.isSuccessful,
                body = response.body?.string().orEmpty()
            )
        }
    }

    suspend fun fetchDriveBackupPreview(accessToken: String): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferences.getOnce()
            if (prefs.offlineMode) throw IOException("Offline Mode is enabled.")

            val scopeCheck = verifyAccessTokenScopes(accessToken)
            if (scopeCheck.errorDetail == null && !scopeCheck.hasDriveFileScope) {
                throw IOException(
                    "Access token is missing $DRIVE_FILE_SCOPE_URI (scopes: ${
                        scopeCheck.scopes.ifEmpty { listOf("none") }.joinToString(", ")
                    })."
                )
            }

            val fileId = findBackupFileId(accessToken)
                ?: throw IOException("No Gala Player backup found in Google Drive yet.")

            val request = Request.Builder()
                .url("$DRIVE_FILES_URL/$fileId?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val formatted = parseDriveApiError(response.code, raw)
                    Log.e(TAG, "Drive backup download failed: $formatted")
                    throw IOException(formatted)
                }
                DriveBackupSerializer.inspect(raw)
                    ?: throw IOException("Backup file format is incompatible.")
            }
        }
    }

    private fun findBackupFileId(accessToken: String): String? {
        val query = URLEncoder.encode("name='${DriveBackupSerializer.BACKUP_FILE_NAME}' and trashed=false", "UTF-8")
        val url = "$DRIVE_FILES_URL?q=$query&fields=files(id,name,modifiedTime)&orderBy=modifiedTime%20desc&pageSize=1"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val formatted = parseDriveApiError(response.code, raw)
                Log.e(TAG, "Drive backup lookup failed: $formatted")
                throw IOException(formatted)
            }
            val obj = JSONObject(raw)
            val files = obj.optJSONArray("files") ?: return@use null
            if (files.length() == 0) null
            else files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
        }
    }

    private fun parseDriveApiError(httpCode: Int, rawBody: String): String {
        val parsed = runCatching {
            val errObj = JSONObject(rawBody).optJSONObject("error") ?: return@runCatching null
            val message = errObj.optString("message").takeIf { it.isNotBlank() }
            val status = errObj.optString("status").takeIf { it.isNotBlank() }
            val reason = errObj.optJSONArray("errors")
                ?.optJSONObject(0)
                ?.optString("reason")
                ?.takeIf { it.isNotBlank() }
            val parts = listOfNotNull(status, reason).joinToString("/")
            if (parts.isNotEmpty() && message != null) "Drive API error $httpCode ($parts): $message"
            else if (message != null) "Drive API error $httpCode: $message"
            else null
        }.getOrNull()
        return parsed ?: "Drive API error $httpCode: ${rawBody.take(220).ifBlank { "Empty error body" }}"
    }

    private fun parseOAuthErrorBody(httpCode: Int, rawBody: String): String {
        val parsed = runCatching {
            val json = JSONObject(rawBody)
            val err = json.optString("error").takeIf { it.isNotBlank() }
            val desc = json.optString("error_description").takeIf { it.isNotBlank() }
            listOfNotNull(err, desc).joinToString(": ").takeIf { it.isNotBlank() }
        }.getOrNull()
        return "OAuth tokeninfo HTTP $httpCode: ${parsed ?: rawBody.take(180)}"
    }

    suspend fun applyBackupJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = DriveBackupSerializer.decode(rawJson)
                ?: throw IOException("Invalid Gala Player backup file.")

            // Merge playlists & cross-refs
            if (decoded.playlists.isNotEmpty()) dao.upsertPlaylists(decoded.playlists)
            if (decoded.playlistTracks.isNotEmpty()) dao.upsertPlaylistCrossRefs(decoded.playlistTracks)
            // Merge custom EQ presets
            if (decoded.customEqPresets.isNotEmpty()) dao.upsertEqPresets(decoded.customEqPresets)
            // Merge lyrics
            if (decoded.lyrics.isNotEmpty()) dao.upsertAllLyrics(decoded.lyrics)
            // Merge BPM/energy/mood/favorite/play stats for matching local fingerprints
            val localTracks = dao.getAllTracksOnce().associateBy { it.fingerprint }
            var matchedTracks = 0
            decoded.trackMeta.forEach { patch ->
                val local = localTracks[patch.fingerprint]
                if (local != null) {
                    matchedTracks++
                    dao.upsertTrack(
                        local.copy(
                            bpm = patch.bpm ?: local.bpm,
                            energy = patch.energy ?: local.energy,
                            mood = if (patch.mood != "UNANALYZED") patch.mood else local.mood,
                            spectralBrightness = patch.spectralBrightness ?: local.spectralBrightness,
                            analysisStatus = if (patch.bpm != null) patch.analysisStatus else local.analysisStatus,
                            isFavorite = patch.isFavorite || local.isFavorite,
                            playCount = maxOf(patch.playCount, local.playCount),
                            lastPlayedMs = maxOf(patch.lastPlayedMs, local.lastPlayedMs)
                        )
                    )
                }
            }

            decoded.atmosphereMode?.let { preferences.setAtmosphereMode(it) }
            decoded.dynamicArtEnabled?.let { preferences.setDynamicArtEnabled(it) }
            decoded.visualizerStyle?.let { preferences.setVisualizerStyle(it) }
            decoded.visualizerSensitivity?.let { preferences.setVisualizerSensitivity(it) }
            decoded.activeEqPresetId?.let { preferences.setActiveEqPresetId(it) }
            decoded.eqEnabled?.let { preferences.setEqEnabled(it) }

            decoded.playlists.size + decoded.lyrics.size + decoded.customEqPresets.size + matchedTracks
        }
    }

    suspend fun exportToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildSnapshotJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IOException("Unable to open destination file.")
        }
    }

    suspend fun inspectBackupUri(uri: Uri): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IOException("Unable to read selected backup file.")
            DriveBackupSerializer.inspect(raw)
                ?: throw IOException("File is not a valid Gala Player backup JSON.")
        }
    }

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { value ->
                if (cont.isActive) cont.resume(value)
            }
            task.addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
            task.addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
