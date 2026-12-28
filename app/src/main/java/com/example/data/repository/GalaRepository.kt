package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.example.data.analysis.OnDeviceAudioAnalyzer
import com.example.data.local.EqPresetEntity
import com.example.data.local.GalaDao
import com.example.data.local.LyricsEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.scanner.EmbeddedArtworkExtractor
import com.example.data.scanner.MediaStoreScanner
import com.example.model.AnalysisStatus
import com.example.model.LyricsSource
import com.example.model.MoodTag
import com.example.model.SmartPlaylistRule
import com.example.model.SortOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class AnalysisProgress(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentTitle: String = ""
)

data class SmartMixDescriptor(
    val id: String,
    val title: String,
    val subtitle: String,
    val rule: SmartPlaylistRule,
    val isSpecialMostPlayed: Boolean = false,
    val isSpecialRecent: Boolean = false,
    val isSpecialFavorites: Boolean = false
)

class GalaRepository(
    private val context: Context,
    private val dao: GalaDao,
    val scanner: MediaStoreScanner,
    private val analyzer: OnDeviceAudioAnalyzer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var analysisJob: Job? = null

    private val maxArtCacheBytes = (Runtime.getRuntime().maxMemory() / 10L).coerceIn(4L * 1024 * 1024, 16L * 1024 * 1024).toInt()
    private val artCache = object : LruCache<String, Bitmap>(maxArtCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val noArtFingerprints = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private val _analysisProgress = MutableStateFlow(AnalysisProgress())
    val analysisProgress: StateFlow<AnalysisProgress> = _analysisProgress.asStateFlow()

    val allTracks: Flow<List<TrackEntity>> = dao.observeAllTracks()
    val allPlaylists: Flow<List<PlaylistEntity>> = dao.observeAllPlaylists()
    val allPlaylistCrossRefs: Flow<List<PlaylistTrackCrossRef>> = dao.observeAllPlaylistCrossRefs()
    val allEqPresets: Flow<List<EqPresetEntity>> = dao.observeAllEqPresets()

    val builtInSmartMixes: List<SmartMixDescriptor> = listOf(
        SmartMixDescriptor(
            id = "smart_late_night",
            title = "Late Night Velvet",
            subtitle = "Calm energy · < 95 BPM",
            rule = SmartPlaylistRule(minBpm = 50, maxBpm = 95, minEnergy = 0f, maxEnergy = 0.50f)
        ),
        SmartMixDescriptor(
            id = "smart_deep_focus",
            title = "Deep Focus",
            subtitle = "Steady groove · 75–108 BPM",
            rule = SmartPlaylistRule(
                minBpm = 75,
                maxBpm = 108,
                minEnergy = 0.25f,
                maxEnergy = 0.65f,
                moods = setOf(MoodTag.FOCUSED, MoodTag.CHILL, MoodTag.CALM)
            )
        ),
        SmartMixDescriptor(
            id = "smart_golden_groove",
            title = "Golden Groove",
            subtitle = "Warm flow · 95–122 BPM",
            rule = SmartPlaylistRule(minBpm = 95, maxBpm = 122, minEnergy = 0.35f, maxEnergy = 0.78f)
        ),
        SmartMixDescriptor(
            id = "smart_high_pulse",
            title = "High Pulse",
            subtitle = "Energetic · 120–145 BPM",
            rule = SmartPlaylistRule(minBpm = 120, maxBpm = 145, minEnergy = 0.52f, maxEnergy = 1f)
        ),
        SmartMixDescriptor(
            id = "smart_sprint_peak",
            title = "Sprint & Peak",
            subtitle = "Max intensity · 140+ BPM",
            rule = SmartPlaylistRule(minBpm = 140, maxBpm = 220, minEnergy = 0.62f, maxEnergy = 1f)
        ),
        SmartMixDescriptor(
            id = "smart_favorites",
            title = "Favorites",
            subtitle = "Tracks you hearted",
            rule = SmartPlaylistRule(),
            isSpecialFavorites = true
        ),
        SmartMixDescriptor(
            id = "smart_most_played",
            title = "Most Played",
            subtitle = "Your top rotation",
            rule = SmartPlaylistRule(),
            isSpecialMostPlayed = true
        ),
        SmartMixDescriptor(
            id = "smart_recent",
            title = "Recently Added",
            subtitle = "Newest local files",
            rule = SmartPlaylistRule(),
            isSpecialRecent = true
        )
    )

    suspend fun scanAndSyncDeviceLibrary(pruneRemoved: Boolean = true): Int = withContext(Dispatchers.IO) {
        val scanResult = scanner.scanDeviceMediaStore()
        val existingAll = dao.getAllTracksOnce()
        val existingByFp = existingAll.associateBy { it.fingerprint }
        val existingByUri = existingAll.associateBy { it.contentUri }

        val merged = scanResult.tracks.map { scanned ->
            val old = existingByFp[scanned.fingerprint] ?: existingByUri[scanned.contentUri]
            if (old != null) {
                scanned.copy(
                    fingerprint = old.fingerprint,
                    playCount = old.playCount,
                    lastPlayedMs = old.lastPlayedMs,
                    isFavorite = old.isFavorite,
                    bpm = old.bpm,
                    energy = old.energy,
                    mood = old.mood,
                    spectralBrightness = old.spectralBrightness,
                    analysisStatus = old.analysisStatus,
                    sampleRateHz = if (old.sampleRateHz > 0) old.sampleRateHz else scanned.sampleRateHz,
                    bitrateBps = if (old.bitrateBps > 0) old.bitrateBps else scanned.bitrateBps
                )
            } else scanned
        }

        if (merged.isNotEmpty()) {
            dao.upsertTracks(merged)
        }
        if (pruneRemoved && scanResult.succeeded) {
            // Keep manually SAF-imported tracks (folderName == "Imported") + all freshly scanned MediaStore tracks
            val safKeep = existingAll
                .filter { it.folderName == "Imported" }
                .map { it.fingerprint }
            val validSet = (merged.map { it.fingerprint } + safKeep).toSet()
            val allFingerprints = dao.getAllTrackFingerprints()
            val toDelete = allFingerprints.filterNot { it in validSet }
            toDelete.chunked(500).forEach { chunk ->
                dao.deleteTracksByFingerprints(chunk)
            }
        }

        // Only save sidecar lyrics when user has no manually saved lyrics for that track
        scanResult.discoveredLyrics.forEach { sidecar ->
            val existing = dao.getLyricsOnce(sidecar.trackFingerprint)
            if (existing == null || existing.source == LyricsSource.SIDECAR.name) {
                dao.upsertLyrics(sidecar)
            }
        }

        merged.size
    }

    suspend fun installBundledUploadedMusic(): Int = withContext(Dispatchers.IO) {
        val uploaded = scanner.installBundledAssetsToDevice()
        if (uploaded.isEmpty()) return@withContext 0
        val existingByFp = dao.getAllTracksOnce().associateBy { it.fingerprint }
        val merged = uploaded.map { track ->
            val old = existingByFp[track.fingerprint]
            if (old != null) {
                old.copy(
                    contentUri = track.contentUri,
                    folderName = track.folderName
                )
            } else track
        }
        dao.upsertTracks(merged)
        merged.size
    }

    suspend fun importAudioUris(uris: List<Uri>): List<TrackEntity> = withContext(Dispatchers.IO) {
        val existing = dao.getAllTracksOnce().associateBy { it.fingerprint }
        val imported = mutableListOf<TrackEntity>()
        uris.forEach { uri ->
            val scanned = scanner.importSingleAudioUri(uri) ?: return@forEach
            val old = existing[scanned.fingerprint]
            val finalTrack = if (old != null) {
                old.copy(contentUri = scanned.contentUri)
            } else scanned
            dao.upsertTrack(finalTrack)
            imported.add(finalTrack)
        }
        imported
    }

    fun startLibraryAnalysis(forceReanalyze: Boolean = false) {
        if (analysisJob?.isActive == true) return
        analysisJob = scope.launch {
            val targets = if (forceReanalyze) {
                dao.getAllTracksOnce().filter { it.analysisState != AnalysisStatus.MANUAL }
            } else {
                dao.getAllTracksOnce().filter {
                    it.analysisState == AnalysisStatus.PENDING || it.analysisState == AnalysisStatus.FAILED
                }
            }
            if (targets.isEmpty()) {
                _analysisProgress.value = AnalysisProgress(isRunning = false)
                return@launch
            }

            _analysisProgress.value = AnalysisProgress(
                isRunning = true,
                completed = 0,
                total = targets.size,
                currentTitle = targets.first().title
            )

            targets.forEachIndexed { idx, track ->
                _analysisProgress.update {
                    it.copy(completed = idx, currentTitle = track.title)
                }
                val enriched = scanner.enrichAudioTechnicalInfo(track)
                if (enriched.sampleRateHz != track.sampleRateHz || enriched.bitrateBps != track.bitrateBps) {
                    dao.upsertTrack(enriched)
                }
                dao.updateAnalysis(
                    track.fingerprint, track.bpm, track.energy, track.mood,
                    track.spectralBrightness, AnalysisStatus.ANALYZING.name
                )
                val result = analyzer.analyze(track.contentUri, track.durationMs)
                if (result != null) {
                    dao.updateAnalysis(
                        fingerprint = track.fingerprint,
                        bpm = result.bpm,
                        energy = result.energy,
                        mood = result.mood.name,
                        brightness = result.spectralBrightness,
                        status = AnalysisStatus.DONE.name
                    )
                } else {
                    dao.updateAnalysis(
                        fingerprint = track.fingerprint,
                        bpm = null,
                        energy = null,
                        mood = MoodTag.UNANALYZED.name,
                        brightness = null,
                        status = AnalysisStatus.FAILED.name
                    )
                }
            }

            _analysisProgress.value = AnalysisProgress(
                isRunning = false,
                completed = targets.size,
                total = targets.size,
                currentTitle = ""
            )
        }
    }

    fun pauseAnalysis() {
        analysisJob?.cancel()
        analysisJob = null
        _analysisProgress.update { it.copy(isRunning = false) }
    }

    suspend fun updateManualTrackAnalysis(fingerprint: String, bpm: Int, energy: Float, mood: MoodTag) {
        dao.updateAnalysis(
            fingerprint = fingerprint,
            bpm = bpm.coerceIn(40, 240),
            energy = energy.coerceIn(0f, 1f),
            mood = mood.name,
            brightness = null,
            status = AnalysisStatus.MANUAL.name
        )
    }

    suspend fun setFavorite(fingerprint: String, favorite: Boolean) =
        dao.setFavorite(fingerprint, favorite)

    suspend fun recordPlay(fingerprint: String) = dao.recordPlay(fingerprint)

    fun observeLyrics(fingerprint: String): Flow<LyricsEntity?> = dao.observeLyrics(fingerprint)

    suspend fun getLyricsOnce(fingerprint: String): LyricsEntity? = dao.getLyricsOnce(fingerprint)

    suspend fun saveLyrics(fingerprint: String, rawLrc: String, source: LyricsSource, offsetMs: Long = 0L) {
        dao.upsertLyrics(
            LyricsEntity(
                trackFingerprint = fingerprint,
                rawLrc = rawLrc,
                offsetMs = offsetMs,
                source = source.name,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateLyricsOffset(fingerprint: String, offsetMs: Long) {
        dao.updateLyricsOffset(fingerprint, offsetMs.coerceIn(-10_000L, 10_000L))
    }

    suspend fun deleteLyrics(fingerprint: String) = dao.deleteLyrics(fingerprint)

    suspend fun createPlaylist(name: String, description: String = ""): PlaylistEntity {
        val playlist = PlaylistEntity(
            id = "pl_${UUID.randomUUID().toString().take(12)}",
            name = name.trim(),
            description = description.trim(),
            isSmart = false
        )
        dao.upsertPlaylist(playlist)
        return playlist
    }

    suspend fun createSmartPlaylist(name: String, description: String, rule: SmartPlaylistRule): PlaylistEntity {
        val playlist = PlaylistEntity(
            id = "spl_${UUID.randomUUID().toString().take(12)}",
            name = name.trim(),
            description = description.trim(),
            isSmart = true,
            minBpm = rule.minBpm,
            maxBpm = rule.maxBpm,
            minEnergy = rule.minEnergy,
            maxEnergy = rule.maxEnergy,
            moodCsv = rule.moods.joinToString(",") { it.name },
            formatFilter = rule.formatFilter
        )
        dao.upsertPlaylist(playlist)
        return playlist
    }

    suspend fun renamePlaylist(playlistId: String, name: String, description: String) {
        val existing = dao.getAllPlaylistsOnce().firstOrNull { it.id == playlistId } ?: return
        dao.upsertPlaylist(
            existing.copy(
                name = name.trim(),
                description = description.trim(),
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: String) = dao.deletePlaylistWithTracks(playlistId)

    suspend fun addTrackToPlaylist(playlistId: String, trackFingerprint: String) {
        addTracksToPlaylist(playlistId, listOf(trackFingerprint))
    }

    suspend fun addTracksToPlaylist(playlistId: String, trackFingerprints: List<String>) {
        if (trackFingerprints.isEmpty()) return
        val existing = dao.getPlaylistCrossRefsOnce(playlistId)
        val existingSet = existing.map { it.trackFingerprint }.toSet()
        val toAdd = trackFingerprints.distinct().filterNot { it in existingSet }
        if (toAdd.isEmpty()) return
        val newRefs = toAdd.mapIndexed { offset, fp ->
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackFingerprint = fp,
                position = existing.size + offset
            )
        }
        dao.upsertPlaylistCrossRefs(newRefs)
    }

    suspend fun moveTrackInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        val ordered = dao.getPlaylistCrossRefsOnce(playlistId)
            .map { it.trackFingerprint }
            .toMutableList()
        if (fromIndex !in ordered.indices || toIndex !in ordered.indices || fromIndex == toIndex) return
        val item = ordered.removeAt(fromIndex)
        ordered.add(toIndex, item)
        dao.replacePlaylistTracks(playlistId, ordered)
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackFingerprint: String) =
        dao.removeTrackFromPlaylist(playlistId, trackFingerprint)

    suspend fun saveCustomEqPreset(
        name: String,
        bandLevels: List<Int>,
        bassBoost: Int,
        virtualizer: Int,
        reverbPreset: Int
    ): EqPresetEntity {
        val preset = EqPresetEntity(
            id = "eq_${UUID.randomUUID().toString().take(10)}",
            name = name.trim(),
            isBuiltIn = false,
            bandLevelsCsv = bandLevels.joinToString(","),
            bassBoostStrength = bassBoost,
            virtualizerStrength = virtualizer,
            reverbPreset = reverbPreset,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertEqPreset(preset)
        return preset
    }

    suspend fun deleteCustomEqPreset(id: String) = dao.deleteCustomEqPreset(id)

    fun filterSmartTracks(tracks: List<TrackEntity>, rule: SmartPlaylistRule): List<TrackEntity> {
        return tracks.filter { track ->
            val formatMatch = rule.formatFilter.isBlank() ||
                track.formatBadge.equals(rule.formatFilter, ignoreCase = true)
            if (!formatMatch) return@filter false

            val bpm = track.bpm ?: return@filter false
            val energy = track.energy ?: return@filter false
            val bpmMatch = bpm in rule.minBpm..rule.maxBpm
            val energyMatch = energy in rule.minEnergy..rule.maxEnergy
            val moodMatch = rule.moods.isEmpty() || rule.moods.contains(track.moodTag)
            bpmMatch && energyMatch && moodMatch
        }.sortedBy { it.bpm ?: Int.MAX_VALUE }
    }

    fun sortTracks(tracks: List<TrackEntity>, option: SortOption): List<TrackEntity> = when (option) {
        SortOption.BPM_ASC -> tracks.sortedWith(compareBy({ it.bpm == null }, { it.bpm ?: Int.MAX_VALUE }, { it.title }))
        SortOption.BPM_DESC -> tracks.sortedWith(compareBy({ it.bpm == null }, { -(it.bpm ?: -1) }, { it.title }))
        SortOption.ENERGY_DESC -> tracks.sortedWith(compareBy({ it.energy == null }, { -(it.energy ?: -1f) }, { it.title }))
        SortOption.TITLE -> tracks.sortedBy { it.title.lowercase() }
        SortOption.ARTIST -> tracks.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }))
        SortOption.DATE_ADDED -> tracks.sortedByDescending { it.dateAddedMs }
        SortOption.DURATION -> tracks.sortedByDescending { it.durationMs }
        SortOption.FORMAT -> tracks.sortedWith(compareBy({ it.formatBadge }, { it.title.lowercase() }))
    }

    private fun decodeSampledFile(file: java.io.File, maxDimensionPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while ((bounds.outWidth / sample) > maxDimensionPx * 2 || (bounds.outHeight / sample) > maxDimensionPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun decodeSampledUri(uri: Uri, maxDimensionPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while ((bounds.outWidth / sample) > maxDimensionPx * 2 || (bounds.outHeight / sample) > maxDimensionPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }.getOrNull()

    suspend fun loadTrackArtworkBitmap(track: TrackEntity, customArtPath: String? = null): Bitmap? = withContext(Dispatchers.IO) {
        if (!customArtPath.isNullOrBlank()) {
            val cacheKey = "${track.fingerprint}|$customArtPath"
            artCache.get(cacheKey)?.let { return@withContext it }
            val file = java.io.File(customArtPath)
            if (file.exists()) {
                val customBitmap = decodeSampledFile(file, maxDimensionPx = 640)
                if (customBitmap != null) {
                    artCache.put(cacheKey, customBitmap)
                    return@withContext customBitmap
                }
            }
        }
        artCache.get(track.fingerprint)?.let { return@withContext it }
        if (noArtFingerprints.contains(track.fingerprint)) return@withContext null

        val embedded = EmbeddedArtworkExtractor.extractBitmap(
            context = context,
            uri = Uri.parse(track.contentUri),
            maxDimensionPx = 640
        )

        val resolved = embedded ?: run {
            scanner.getAlbumArtUri(track.albumId)?.let { uri ->
                decodeSampledUri(uri, maxDimensionPx = 640)
            }
        }

        if (resolved != null) {
            artCache.put(track.fingerprint, resolved)
        } else {
            noArtFingerprints.add(track.fingerprint)
        }
        resolved
    }
}
