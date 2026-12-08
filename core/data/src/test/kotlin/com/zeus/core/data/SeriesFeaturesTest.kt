package com.zeus.core.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.zeus.core.data.db.EpisodeEntity
import com.zeus.core.data.db.EpisodeFileEntity
import com.zeus.core.data.db.SeriesEntity
import com.zeus.core.data.db.ZeusDatabase
import com.zeus.core.data.repository.RssAutomationRepositoryImpl
import com.zeus.core.data.repository.SeriesRepositoryImpl
import com.zeus.core.domain.model.ParsedEpisode
import com.zeus.core.domain.model.PreferredQuality
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.TmdbSearchCandidate
import com.zeus.core.network.tmdb.TmdbSeriesClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SeriesFeaturesTest {

    @Test
    fun `90 percent watched rule marks watched and ignores under 5 percent`() {
        val shortSession = SeriesRepositoryImpl.computeWatchProgressOutcome(
            positionMs = 40_000L, // 4%
            durationMs = 1_000_000L,
            alreadyWatched = false,
        )
        assertTrue(shortSession.ignoreShortSession)
        assertFalse(shortSession.watched)

        val midSession = SeriesRepositoryImpl.computeWatchProgressOutcome(
            positionMs = 500_000L, // 50%
            durationMs = 1_000_000L,
            alreadyWatched = false,
        )
        assertFalse(midSession.ignoreShortSession)
        assertFalse(midSession.watched)
        assertEquals(500_000L, midSession.storedPositionMs)

        val completeSession = SeriesRepositoryImpl.computeWatchProgressOutcome(
            positionMs = 910_000L, // 91%
            durationMs = 1_000_000L,
            alreadyWatched = false,
        )
        assertFalse(completeSession.ignoreShortSession)
        assertTrue(completeSession.watched)
        assertEquals(1_000_000L, completeSession.storedPositionMs)
    }

    @Test
    fun `continue watching prioritizes in-progress, falls back to next unwatched, respects 7-day hide and limit 10`() {
        val seriesMap = (1..12).associate { idx ->
            "s$idx" to SeriesEntity(
                id = "s$idx",
                title = "Show $idx",
                addedAt = idx.toLong(),
                updatedAt = idx.toLong() * 1000L,
            )
        }
        val episodes = mutableListOf<EpisodeEntity>()
        for (idx in 1..12) {
            val baseTime = idx.toLong() * 10_000L
            if (idx == 1) {
                // Series 1 has E01 watched and E02 in progress -> must pick E02
                episodes += EpisodeEntity("s1_e1", "s1", "s1_S01", 1, 1, "E1", watched = true, updatedAt = baseTime)
                episodes += EpisodeEntity("s1_e2", "s1", "s1_S01", 1, 2, "E2", watched = false, watchPositionMs = 120_000L, watchDurationMs = 2_400_000L, updatedAt = 105_000L)
            } else {
                // Others have E01 watched and E02 unwatched -> must pick E02
                episodes += EpisodeEntity("s${idx}_e1", "s$idx", "s${idx}_S01", 1, 1, "E1", watched = true, updatedAt = baseTime)
                episodes += EpisodeEntity("s${idx}_e2", "s$idx", "s${idx}_S01", 1, 2, "E2", watched = false, updatedAt = baseTime)
            }
        }

        // Hide series 12's E02 (simulating 7-day X dismiss)
        val hiddenIds = setOf("s12_e2")
        val result = SeriesRepositoryImpl.buildContinueWatchingList(
            episodes = episodes,
            seriesMap = seriesMap,
            hiddenIds = hiddenIds,
            filesByEp = emptyMap<String, List<EpisodeFileEntity>>(),
            limit = 10,
        )

        assertEquals(10, result.size)
        assertFalse(result.any { it.episode.id == "s12_e2" })
        // Series 11 has the highest non-hidden timestamp, Series 2..11 + Series 1
        assertEquals("s11_e2", result.first().episode.id)
        assertTrue(result.any { it.episode.id == "s1_e2" })
    }

    @Test
    fun `tmdb candidate matcher prefers exact title and matching year`() {
        val client = TmdbSeriesClient(OkHttpClient(), Json { ignoreUnknownKeys = true })
        val candidates = listOf(
            TmdbSearchCandidate(tmdbId = 1, title = "Dune: Prophecy", year = 2024, popularity = 500.0),
            TmdbSearchCandidate(tmdbId = 2, title = "Dune", year = 2000, popularity = 40.0),
            TmdbSearchCandidate(tmdbId = 3, title = "Dune", year = 2021, popularity = 120.0),
        )
        val picked = client.pickBestCandidate("Dune", 2021, candidates)
        assertNotNull(picked)
        assertEquals(3, picked?.tmdbId)
    }

    @Test
    fun `rss automation enforces watchlist-only safety and filters days, blocked groups, and quality`() {
        val watchedSeries = listOf(
            SeriesEntity(id = "tmdb_100", title = "Severance", year = 2022, addedAt = 1L, updatedAt = 1L),
        )
        val nonWatchlistParsed = ParsedEpisode(title = "Random Show", season = 1, episode = 1, quality = "1080p")
        assertNull(RssAutomationRepositoryImpl.matchWatchlistSeries(nonWatchlistParsed, watchedSeries))

        val watchlistParsed = ParsedEpisode(
            title = "Severance",
            season = 2,
            episode = 3,
            quality = "1080p",
            releaseGroup = "NTb",
        )
        assertNotNull(RssAutomationRepositoryImpl.matchWatchlistSeries(watchlistParsed, watchedSeries))

        val rule = RssSeriesRule(
            seriesId = "tmdb_100",
            allowedDaysCsv = "FRI,SAT",
            blockedGroupsCsv = "BADGRP,YIFY",
        )
        assertTrue(RssAutomationRepositoryImpl.passesRssRules(watchlistParsed, PreferredQuality.Q_1080P, rule, "FRI"))
        assertFalse(RssAutomationRepositoryImpl.passesRssRules(watchlistParsed, PreferredQuality.Q_1080P, rule, "MON"))
        assertFalse(
            RssAutomationRepositoryImpl.passesRssRules(
                watchlistParsed.copy(releaseGroup = "YIFY"),
                PreferredQuality.Q_1080P,
                rule,
                "FRI",
            ),
        )
        assertFalse(
            RssAutomationRepositoryImpl.passesRssRules(
                watchlistParsed.copy(quality = "720p"),
                PreferredQuality.Q_1080P,
                rule,
                "FRI",
            ),
        )
    }

    @Test
    fun `room MIGRATION_1_2 preserves existing v1 rows and creates all v2 tables cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "zeus_migration_test.db"
        context.deleteDatabase(dbName)

        // Create clean v1 schema SQLite DB directly
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `accounts` (
                                `id` TEXT NOT NULL, `providerType` TEXT NOT NULL, `username` TEXT NOT NULL,
                                `email` TEXT NOT NULL, `isPremium` INTEGER NOT NULL, `premiumExpiresEpochMs` INTEGER,
                                `points` INTEGER NOT NULL, `storageUsedBytes` INTEGER NOT NULL, `storageTotalBytes` INTEGER NOT NULL,
                                `isActive` INTEGER NOT NULL, `lastSyncedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounts_providerType` ON `accounts` (`providerType`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounts_isActive` ON `accounts` (`isActive`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `torrents` (
                                `id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `providerType` TEXT NOT NULL,
                                `title` TEXT NOT NULL, `infoHash` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL,
                                `progress` REAL NOT NULL, `status` TEXT NOT NULL, `speedBytesPerSec` INTEGER NOT NULL,
                                `seeders` INTEGER NOT NULL, `addedAtEpochMs` INTEGER NOT NULL, `filesJson` TEXT NOT NULL,
                                `primaryDownloadLink` TEXT, `resumePositionMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_torrents_accountId` ON `torrents` (`accountId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_torrents_providerType` ON `torrents` (`providerType`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_torrents_status` ON `torrents` (`status`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_torrents_addedAtEpochMs` ON `torrents` (`addedAtEpochMs`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_torrents_title` ON `torrents` (`title`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `transfers` (
                                `id` TEXT NOT NULL, `torrentId` TEXT, `accountId` TEXT NOT NULL,
                                `providerType` TEXT NOT NULL, `title` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL,
                                `localUri` TEXT, `totalBytes` INTEGER NOT NULL, `downloadedBytes` INTEGER NOT NULL,
                                `speedBytesPerSec` INTEGER NOT NULL, `status` TEXT NOT NULL, `errorMessage` TEXT,
                                `workRequestId` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_accountId` ON `transfers` (`accountId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_status` ON `transfers` (`status`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_createdAtEpochMs` ON `transfers` (`createdAtEpochMs`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_torrentId` ON `transfers` (`torrentId`)")
                        db.execSQL(
                            """
                            INSERT INTO transfers VALUES (
                                'tr_v1', NULL, 'acc_1', 'TORBOX', 'Existing File', 'https://example.com/a.mkv',
                                NULL, 1000, 500, 0, 'PAUSED', NULL, NULL, 100, 200
                            )
                            """.trimIndent(),
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        openHelper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, ZeusDatabase::class.java, dbName)
            .addMigrations(ZeusDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        val cursor = migratedDb.openHelper.readableDatabase.query(
            "SELECT isAutoDownloaded FROM transfers WHERE id = 'tr_v1'",
        )
        assertTrue(cursor.moveToFirst())
        assertEquals(0, cursor.getInt(0))
        cursor.close()

        // Verify all new v2 DAOs work after migration
        runBlocking {
            assertEquals(0, migratedDb.seriesDao().getAllOnce().size)
            assertEquals(0, migratedDb.watchlistDao().getAllOnce().size)
            assertEquals(0, migratedDb.downloadChunkDao().getByTransfer("tr_v1").size)
        }
        migratedDb.close()
        context.deleteDatabase(dbName)
    }
}
