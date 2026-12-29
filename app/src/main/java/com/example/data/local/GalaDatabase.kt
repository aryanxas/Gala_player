package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        TrackEntity::class,
        LyricsEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        EqPresetEntity::class,
        BrowserShortcutEntity::class,
        BrowserHistoryEntity::class,
        BrowserDownloadEntity::class,
        ListeningHistoryEntity::class,
        TrackSignalEntity::class,
        GenreAffinityEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class GalaDatabase : RoomDatabase() {
    abstract fun galaDao(): GalaDao
    abstract fun browserDao(): BrowserDao
    abstract fun tasteHistoryDao(): TasteHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: GalaDatabase? = null

        val builtInEqPresets: List<EqPresetEntity> = listOf(
            EqPresetEntity(
                id = "builtin_flat",
                name = "Flat Studio",
                isBuiltIn = true,
                bandLevelsCsv = "0,0,0,0,0",
                bassBoostStrength = 0,
                virtualizerStrength = 0,
                reverbPreset = 0
            ),
            EqPresetEntity(
                id = "builtin_cozy",
                name = "Late Night Cozy",
                isBuiltIn = true,
                bandLevelsCsv = "320,180,0,120,-120",
                bassBoostStrength = 260,
                virtualizerStrength = 280,
                reverbPreset = 1
            ),
            EqPresetEntity(
                id = "builtin_bass",
                name = "Deep Velvet Bass",
                isBuiltIn = true,
                bandLevelsCsv = "620,400,60,120,180",
                bassBoostStrength = 650,
                virtualizerStrength = 220,
                reverbPreset = 0
            ),
            EqPresetEntity(
                id = "builtin_vocal",
                name = "Vocal Clarity",
                isBuiltIn = true,
                bandLevelsCsv = "-140,80,460,340,160",
                bassBoostStrength = 80,
                virtualizerStrength = 340,
                reverbPreset = 0
            ),
            EqPresetEntity(
                id = "builtin_electronic",
                name = "Neon Electronic",
                isBuiltIn = true,
                bandLevelsCsv = "540,260,-100,320,520",
                bassBoostStrength = 520,
                virtualizerStrength = 480,
                reverbPreset = 2
            ),
            EqPresetEntity(
                id = "builtin_acoustic",
                name = "Warm Acoustic",
                isBuiltIn = true,
                bandLevelsCsv = "220,140,180,280,260",
                bassBoostStrength = 140,
                virtualizerStrength = 360,
                reverbPreset = 1
            ),
            EqPresetEntity(
                id = "builtin_obsidian_sub",
                name = "Obsidian Sub",
                isBuiltIn = true,
                bandLevelsCsv = "780,520,-60,120,260",
                bassBoostStrength = 820,
                virtualizerStrength = 260,
                reverbPreset = 0
            ),
            EqPresetEntity(
                id = "builtin_phonk",
                name = "Phonk / Trap",
                isBuiltIn = true,
                bandLevelsCsv = "720,440,-120,380,480",
                bassBoostStrength = 760,
                virtualizerStrength = 420,
                reverbPreset = 1
            ),
            EqPresetEntity(
                id = "builtin_club",
                name = "Club Punch",
                isBuiltIn = true,
                bandLevelsCsv = "580,320,80,360,420",
                bassBoostStrength = 600,
                virtualizerStrength = 520,
                reverbPreset = 2
            ),
            EqPresetEntity(
                id = "builtin_rock",
                name = "Rock & Guitars",
                isBuiltIn = true,
                bandLevelsCsv = "420,180,-120,340,460",
                bassBoostStrength = 300,
                virtualizerStrength = 320,
                reverbPreset = 1
            ),
            EqPresetEntity(
                id = "builtin_lofi",
                name = "Lo-Fi Chill",
                isBuiltIn = true,
                bandLevelsCsv = "360,240,120,-180,-340",
                bassBoostStrength = 340,
                virtualizerStrength = 440,
                reverbPreset = 3
            ),
            EqPresetEntity(
                id = "builtin_classical",
                name = "Classical Air",
                isBuiltIn = true,
                bandLevelsCsv = "160,80,-60,240,420",
                bassBoostStrength = 60,
                virtualizerStrength = 560,
                reverbPreset = 4
            ),
            EqPresetEntity(
                id = "builtin_podcast",
                name = "Podcast / Voice",
                isBuiltIn = true,
                bandLevelsCsv = "-320,-80,520,420,120",
                bassBoostStrength = 0,
                virtualizerStrength = 120,
                reverbPreset = 0
            ),
            EqPresetEntity(
                id = "builtin_treble_spark",
                name = "Treble Spark",
                isBuiltIn = true,
                bandLevelsCsv = "-60,0,180,480,680",
                bassBoostStrength = 100,
                virtualizerStrength = 400,
                reverbPreset = 1
            )
        )

        private val legacySeedShortcutIds: Set<String> = setOf(
            "seed_bandcamp", "seed_soundcloud", "seed_fma", "seed_jamendo"
        )

        val defaultBrowserShortcuts: List<BrowserShortcutEntity> = listOf(
            BrowserShortcutEntity(
                id = "seed_manga",
                title = "manga",
                url = "https://mangadex.org",
                accentHex = 0xFFFF6740,
                sortOrder = 0,
                isSpeedDial = true
            ),
            BrowserShortcutEntity(
                id = "seed_downloader",
                title = "downloader",
                url = "https://www.snapyt.app/v2/",
                accentHex = 0xFF00E5FF,
                sortOrder = 1,
                isSpeedDial = true
            ),
            BrowserShortcutEntity(
                id = "seed_movie",
                title = "MOVIE",
                url = "https://search.brave.com/search?q=bollyflix&source=android",
                accentHex = 0xFFFFB74D,
                sortOrder = 2,
                isSpeedDial = true
            ),
            BrowserShortcutEntity(
                id = "seed_youtube",
                title = "YouTube",
                url = "https://www.youtube.com",
                accentHex = 0xFFFF2D20,
                sortOrder = 3,
                isSpeedDial = true
            ),
            BrowserShortcutEntity(
                id = "seed_instagram",
                title = "Instagram",
                url = "https://www.instagram.com",
                accentHex = 0xFFE1306C,
                sortOrder = 4,
                isSpeedDial = true
            )
        )

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `browser_shortcuts` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `accentHex` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isSpeedDial` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `browser_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `visitedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `browser_downloads` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `downloadManagerId` INTEGER NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `subfolder` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `bytesDownloaded` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `localUri` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "DELETE FROM `browser_shortcuts` WHERE `id` IN ('seed_bandcamp','seed_soundcloud','seed_fma','seed_jamendo')"
                )
                defaultBrowserShortcuts.forEach { sc ->
                    val cv = ContentValues().apply {
                        put("id", sc.id)
                        put("title", sc.title)
                        put("url", sc.url)
                        put("accentHex", sc.accentHex)
                        put("sortOrder", sc.sortOrder)
                        put("isSpeedDial", if (sc.isSpeedDial) 1 else 0)
                    }
                    db.insert("browser_shortcuts", SQLiteDatabase.CONFLICT_REPLACE, cv)
                }
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `trackKey` TEXT NOT NULL,
                        `pageUrl` TEXT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `artworkUrl` TEXT NOT NULL,
                        `genre` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_trackKey` ON `listening_history` (`trackKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_timestampMs` ON `listening_history` (`timestampMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_genre` ON `listening_history` (`genre`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_artist` ON `listening_history` (`artist`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_history_eventType_timestampMs` ON `listening_history` (`eventType`, `timestampMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_signals` (
                        `trackKey` TEXT NOT NULL,
                        `pageUrl` TEXT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `artworkUrl` TEXT NOT NULL,
                        `genre` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `playCount` INTEGER NOT NULL,
                        `completionCount` INTEGER NOT NULL,
                        `skipCount` INTEGER NOT NULL,
                        `playlistAddCount` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `isExcluded` INTEGER NOT NULL,
                        `lastPlayedMs` INTEGER NOT NULL,
                        `lastSkippedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`trackKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_signals_genre` ON `track_signals` (`genre`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_signals_artist` ON `track_signals` (`artist`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_signals_lastPlayedMs` ON `track_signals` (`lastPlayedMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_signals_isFavorite` ON `track_signals` (`isFavorite`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_signals_isExcluded` ON `track_signals` (`isExcluded`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `genre_affinity` (
                        `genre` TEXT NOT NULL,
                        `playCount` INTEGER NOT NULL,
                        `skipCount` INTEGER NOT NULL,
                        `isExplicitlySelected` INTEGER NOT NULL,
                        `score` REAL NOT NULL,
                        `lastUpdatedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`genre`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_genre_affinity_score` ON `genre_affinity` (`score`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_genre_affinity_isExplicitlySelected` ON `genre_affinity` (`isExplicitlySelected`)")

                // Performance indexes for frequently sorted columns
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_lastPlayedMs` ON `tracks` (`lastPlayedMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_browser_history_visitedAtMs` ON `browser_history` (`visitedAtMs`)")
            }
        }

        private fun seedEqPresetsSync(db: SupportSQLiteDatabase) {
            builtInEqPresets.forEach { preset ->
                val cv = ContentValues().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("isBuiltIn", if (preset.isBuiltIn) 1 else 0)
                    put("bandLevelsCsv", preset.bandLevelsCsv)
                    put("bassBoostStrength", preset.bassBoostStrength)
                    put("virtualizerStrength", preset.virtualizerStrength)
                    put("reverbPreset", preset.reverbPreset)
                    put("updatedAtMs", preset.updatedAtMs)
                }
                db.insert("eq_presets", SQLiteDatabase.CONFLICT_IGNORE, cv)
            }
        }

        private fun seedDefaultShortcutsSync(db: SupportSQLiteDatabase) {
            defaultBrowserShortcuts.forEach { sc ->
                val cv = ContentValues().apply {
                    put("id", sc.id)
                    put("title", sc.title)
                    put("url", sc.url)
                    put("accentHex", sc.accentHex)
                    put("sortOrder", sc.sortOrder)
                    put("isSpeedDial", if (sc.isSpeedDial) 1 else 0)
                }
                db.insert("browser_shortcuts", SQLiteDatabase.CONFLICT_IGNORE, cv)
            }
        }

        fun getInstance(context: Context): GalaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GalaDatabase::class.java,
                    "gala_player.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            // Seed synchronously inside the DB creation transaction (no INSTANCE race)
                            seedEqPresetsSync(db)
                            seedDefaultShortcutsSync(db)
                        }
                    })
                    .build()
                    .also { database ->
                        INSTANCE = database
                        // Backfill newly introduced built-in EQ presets for upgraded installs only
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            try {
                                val existingIds = database.galaDao().getAllEqPresetsOnce().map { it.id }.toSet()
                                val missing = builtInEqPresets.filter { it.id !in existingIds }
                                if (missing.isNotEmpty()) {
                                    database.galaDao().upsertEqPresets(missing)
                                }
                                val currentShortcuts = database.browserDao().getAllShortcutsOnce()
                                val hasLegacy = currentShortcuts.any { it.id in legacySeedShortcutIds }
                                if (hasLegacy) {
                                    legacySeedShortcutIds.forEach { database.browserDao().deleteShortcutById(it) }
                                    database.browserDao().upsertShortcuts(defaultBrowserShortcuts)
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                // Best-effort startup backfill; avoid crashing on Room/SQLite errors.
                            }
                        }
                    }
            }
        }
    }
}
