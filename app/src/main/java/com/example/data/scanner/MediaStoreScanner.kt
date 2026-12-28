package com.example.data.scanner

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.model.LyricsSource
import com.example.model.TrackUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ScanResult(
    val tracks: List<TrackEntity>,
    val discoveredLyrics: List<LyricsEntity>,
    val succeeded: Boolean = true
)

class MediaStoreScanner(private val context: Context) {

    suspend fun scanDeviceMediaStore(): ScanResult = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<TrackEntity>()
        val sidecarLyrics = mutableListOf<LyricsEntity>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.BITRATE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 15000"

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                } else -1

                while (cursor.moveToNext()) {
                    val duration = cursor.getLong(durationCol)
                    if (duration < 5_000L) continue // Ignore tiny UI chimes/notifications

                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val displayName = cursor.getString(displayNameCol).orEmpty()
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.')
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") {
                        "Unknown Artist"
                    } else rawArtist
                    val rawAlbum = cursor.getString(albumCol)
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") {
                        "Single"
                    } else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)
                    val mime = cursor.getString(mimeCol) ?: "audio/*"
                    val size = cursor.getLong(sizeCol)
                    val dateAdded = cursor.getLong(dateAddedCol) * 1000L
                    val bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) else null

                    val folderName = when {
                        !relativePath.isNullOrBlank() ->
                            relativePath.trimEnd('/').substringAfterLast('/', "Music")
                        !filePath.isNullOrBlank() ->
                            File(filePath).parentFile?.name ?: "Music"
                        else -> "Music"
                    }

                    val formatBadge = TrackUtils.extractFormatBadge(mime, displayName)
                    val fingerprint = TrackUtils.buildFingerprint(title, artist, duration, displayName)

                    val track = TrackEntity(
                        fingerprint = fingerprint,
                        contentUri = contentUri.toString(),
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        folderName = folderName,
                        displayName = displayName,
                        durationMs = duration,
                        mimeType = mime,
                        formatBadge = formatBadge,
                        bitrateBps = bitrate,
                        sampleRateHz = 0,
                        sizeBytes = size,
                        dateAddedMs = dateAdded
                    )
                    tracks.add(track)

                    // Look for sidecar .lrc lyrics beside file when filesystem path is readable
                    if (!filePath.isNullOrBlank()) {
                        val lrcFile = File(filePath.substringBeforeLast('.') + ".lrc")
                        if (lrcFile.exists() && lrcFile.canRead() && lrcFile.length() in 10..500_000) {
                            runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull()
                                ?.takeIf { it.isNotBlank() }
                                ?.let { rawLrc ->
                                    sidecarLyrics.add(
                                        LyricsEntity(
                                            trackFingerprint = fingerprint,
                                            rawLrc = rawLrc,
                                            source = LyricsSource.SIDECAR.name
                                        )
                                    )
                                }
                        }
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext ScanResult(emptyList(), emptyList(), succeeded = false)
        } catch (_: Throwable) {
            return@withContext ScanResult(emptyList(), emptyList(), succeeded = false)
        }

        ScanResult(tracks, sidecarLyrics, succeeded = true)
    }

    suspend fun installBundledAssetsToDevice(): List<TrackEntity> = withContext(Dispatchers.IO) {
        val assetFolder = "music"
        val supportedExts = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "aiff", "webm")
        val assetFiles = runCatching { context.assets.list(assetFolder)?.toList() }.getOrNull()
            ?.filter { name -> name.substringAfterLast('.', "").lowercase() in supportedExts }
            .orEmpty()
        if (assetFiles.isEmpty()) return@withContext emptyList()

        val importedFallbackTracks = mutableListOf<TrackEntity>()
        val relPath = "${Environment.DIRECTORY_MUSIC}/GalaPlayer/"

        assetFiles.forEach { fileName ->
            val mimeType = guessAudioMimeType(fileName)
            var storedInMediaStore = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val existingUri = findExistingMediaStoreUri(collection, fileName, relPath)
                    val targetUri = existingUri ?: run {
                        val values = ContentValues().apply {
                            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                            put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                            put(MediaStore.Audio.Media.IS_MUSIC, 1)
                            put(MediaStore.Audio.Media.IS_PENDING, 1)
                        }
                        val inserted = context.contentResolver.insert(collection, values)
                        if (inserted != null) {
                            context.contentResolver.openOutputStream(inserted)?.use { out ->
                                context.assets.open("$assetFolder/$fileName").use { input ->
                                    input.copyTo(out)
                                }
                            } ?: error("Output stream null for $fileName")
                            val publishValues = ContentValues().apply {
                                put(MediaStore.Audio.Media.IS_PENDING, 0)
                            }
                            context.contentResolver.update(inserted, publishValues, null, null)
                        }
                        inserted
                    }
                    if (targetUri != null) {
                        storedInMediaStore = true
                        importSingleAudioUri(targetUri, overrideFolderName = "GalaPlayer")?.let {
                            importedFallbackTracks.add(it)
                        }
                    }
                }
            }

            if (!storedInMediaStore) {
                runCatching {
                    val musicDir = File(context.filesDir, "music").apply { mkdirs() }
                    val destFile = File(musicDir, fileName)
                    if (!destFile.exists() || destFile.length() == 0L) {
                        context.assets.open("$assetFolder/$fileName").use { input ->
                            destFile.outputStream().use { out -> input.copyTo(out) }
                        }
                    }
                    importSingleAudioUri(Uri.fromFile(destFile))?.let {
                        importedFallbackTracks.add(it)
                    }
                }
            }
        }

        importedFallbackTracks
    }

    private fun findExistingMediaStoreUri(collection: Uri, displayName: String, relPath: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val relBase = relPath.trimEnd('/')
        val args = arrayOf(displayName, "$relBase%")
        return runCatching {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    ContentUris.withAppendedId(collection, id)
                } else null
            }
        }.getOrNull()
    }

    private fun guessAudioMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "m4a", "mp4" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "aiff", "aif" -> "audio/aiff"
            "webm", "weba" -> "audio/webm"
            else -> "audio/*"
        }
    }

    suspend fun importSingleAudioUri(uri: Uri, overrideFolderName: String = "Imported"): TrackEntity? = withContext(Dispatchers.IO) {
        try {
            val isFileUri = uri.scheme.equals("file", ignoreCase = true)
            if (!isFileUri) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "audio_file"
            var sizeBytes = 0L
            if (isFileUri) {
                uri.path?.let { path ->
                    val f = File(path)
                    displayName = f.name
                    sizeBytes = f.length()
                }
            } else {
                runCatching {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                            if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }

            val retriever = MediaMetadataRetriever()
            var title = displayName.substringBeforeLast('.')
            var artist = "Unknown Artist"
            var album = if (overrideFolderName == "GalaPlayer") "Gala Player" else "Imported"
            var durationMs = 0L
            var bitrate = 0
            var sampleRate = 0
            val mimeType = if (isFileUri) {
                guessAudioMimeType(displayName)
            } else {
                context.contentResolver.getType(uri) ?: guessAudioMimeType(displayName)
            }

            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull() ?: 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    sampleRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull() ?: 0
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { retriever.release() }
            }

            val formatBadge = TrackUtils.extractFormatBadge(mimeType, displayName)
            val fingerprint = TrackUtils.buildFingerprint(title, artist, durationMs, displayName)
            TrackEntity(
                fingerprint = fingerprint,
                contentUri = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                albumId = -1L,
                folderName = overrideFolderName,
                displayName = displayName,
                durationMs = durationMs,
                mimeType = mimeType,
                formatBadge = formatBadge,
                bitrateBps = bitrate,
                sampleRateHz = sampleRate,
                sizeBytes = sizeBytes,
                dateAddedMs = System.currentTimeMillis()
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun enrichAudioTechnicalInfo(track: TrackEntity): TrackEntity = withContext(Dispatchers.IO) {
        if (track.sampleRateHz > 0 && track.bitrateBps > 0) return@withContext track
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(track.contentUri))
            val bitrate = track.bitrateBps.takeIf { it > 0 }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
                ?: 0
            val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                track.sampleRateHz.takeIf { it > 0 }
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                    ?: 0
            } else track.sampleRateHz
            track.copy(bitrateBps = bitrate, sampleRateHz = sampleRate)
        } catch (_: Throwable) {
            track
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun getAlbumArtUri(albumId: Long): Uri? {
        if (albumId <= 0L) return null
        return ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        )
    }
}
