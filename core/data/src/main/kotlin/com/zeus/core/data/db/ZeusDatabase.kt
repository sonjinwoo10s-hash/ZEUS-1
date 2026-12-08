package com.zeus.core.data.db

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY isActive DESC, username ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): AccountEntity?

    @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
    suspend fun getById(accountId: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("UPDATE accounts SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE accounts SET isActive = 1 WHERE id = :accountId")
    suspend fun markActive(accountId: String)

    @Transaction
    suspend fun switchActive(accountId: String) {
        clearActiveFlags()
        markActive(accountId)
    }

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteById(accountId: String)
}

@Dao
interface TorrentDao {
    @Query("SELECT * FROM torrents ORDER BY addedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TorrentEntity>>

    @Query("SELECT * FROM torrents WHERE id = :torrentId LIMIT 1")
    fun observeById(torrentId: String): Flow<TorrentEntity?>

    @Query("SELECT * FROM torrents WHERE id = :torrentId LIMIT 1")
    suspend fun getById(torrentId: String): TorrentEntity?

    @Query("SELECT * FROM torrents")
    suspend fun getAllOnce(): List<TorrentEntity>

    @Query("SELECT * FROM torrents WHERE status != 'CACHED'")
    suspend fun getUnavailableOnce(): List<TorrentEntity>

    @Query(
        """
        SELECT * FROM torrents
        WHERE (:query = '' OR title LIKE '%' || :query || '%' OR infoHash LIKE '%' || :query || '%')
          AND (:providerType IS NULL OR providerType = :providerType)
          AND (:status IS NULL OR status = :status)
        ORDER BY addedAtEpochMs DESC
        """,
    )
    fun pagingLibrary(
        query: String,
        providerType: String?,
        status: String?,
    ): PagingSource<Int, TorrentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TorrentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TorrentEntity)

    @Query("UPDATE torrents SET resumePositionMs = :positionMs WHERE id = :torrentId")
    suspend fun updateResumePosition(torrentId: String, positionMs: Long)

    @Query("DELETE FROM torrents WHERE id IN (:torrentIds)")
    suspend fun deleteByIds(torrentIds: List<String>)
}

@Dao
interface TransferDao {
    @Query(
        "SELECT * FROM transfers WHERE status IN ('PENDING', 'RUNNING', 'PAUSED') ORDER BY createdAtEpochMs DESC",
    )
    fun observeActive(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE status IN ('PENDING', 'RUNNING', 'PAUSED')")
    suspend fun getActiveOnce(): List<TransferEntity>

    @Query("SELECT * FROM transfers WHERE status = 'PAUSED'")
    suspend fun getPausedOnce(): List<TransferEntity>

    @Query("SELECT * FROM transfers ORDER BY createdAtEpochMs DESC")
    fun pagingAll(): PagingSource<Int, TransferEntity>

    @Query("SELECT * FROM transfers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransferEntity?

    @Query("SELECT COUNT(*) FROM transfers WHERE status = 'RUNNING'")
    suspend fun countRunning(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TransferEntity)

    @Query(
        """
        UPDATE transfers
        SET status = :status,
            downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            speedBytesPerSec = :speedBytesPerSec,
            localUri = COALESCE(:localUri, localUri),
            errorMessage = :errorMessage,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = :id
        """,
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        localUri: String?,
        errorMessage: String?,
        updatedAtEpochMs: Long,
    )

    @Query("DELETE FROM transfers WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun clearCompleted()
}

@Database(
    entities = [
        AccountEntity::class,
        TorrentEntity::class,
        TransferEntity::class,
        DownloadChunkEntity::class,
        DownloadTelemetryEntity::class,
        SeriesEntity::class,
        SeasonEntity::class,
        EpisodeEntity::class,
        EpisodeFileEntity::class,
        WatchlistEntity::class,
        RssSeriesRuleEntity::class,
        TmdbCacheEntity::class,
        SubtitleOffsetEntity::class,
        ContinueWatchingHiddenEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class ZeusDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun torrentDao(): TorrentDao
    abstract fun transferDao(): TransferDao
    abstract fun downloadChunkDao(): DownloadChunkDao
    abstract fun downloadTelemetryDao(): DownloadTelemetryDao
    abstract fun seriesDao(): SeriesDao
    abstract fun seasonDao(): SeasonDao
    abstract fun episodeDao(): EpisodeDao
    abstract fun episodeFileDao(): EpisodeFileDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun rssSeriesRuleDao(): RssSeriesRuleDao
    abstract fun tmdbCacheDao(): TmdbCacheDao
    abstract fun subtitleOffsetDao(): SubtitleOffsetDao
    abstract fun continueWatchingHiddenDao(): ContinueWatchingHiddenDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE transfers ADD COLUMN isAutoDownloaded INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `download_chunks` (
                        `id` TEXT NOT NULL,
                        `transferId` TEXT NOT NULL,
                        `chunkIndex` INTEGER NOT NULL,
                        `startByte` INTEGER NOT NULL,
                        `endByte` INTEGER NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `completed` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`transferId`) REFERENCES `transfers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_download_chunks_transferId` ON `download_chunks` (`transferId`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `download_telemetry` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `providerType` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `avgSpeedBytesPerSec` INTEGER NOT NULL,
                        `connectionsUsed` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `completedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_download_telemetry_completedAtEpochMs` ON `download_telemetry` (`completedAtEpochMs`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `series` (
                        `id` TEXT NOT NULL,
                        `tmdb_id` INTEGER,
                        `title` TEXT NOT NULL,
                        `original_title` TEXT,
                        `year` INTEGER,
                        `poster_url` TEXT,
                        `backdrop_url` TEXT,
                        `overview` TEXT,
                        `genres` TEXT,
                        `status` TEXT,
                        `network` TEXT,
                        `total_seasons` INTEGER,
                        `total_episodes` INTEGER,
                        `cast_top5` TEXT,
                        `imdb_id` TEXT,
                        `tvdb_id` INTEGER,
                        `preferred_speed` REAL NOT NULL,
                        `preferred_audio_lang` TEXT,
                        `added_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `seasons` (
                        `id` TEXT NOT NULL,
                        `series_id` TEXT NOT NULL,
                        `season_number` INTEGER NOT NULL,
                        `title` TEXT,
                        `poster_url` TEXT,
                        `episode_count` INTEGER,
                        `air_date` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`series_id`) REFERENCES `series`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_seasons_series_id_season_number` ON `seasons` (`series_id`, `season_number`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `episodes` (
                        `id` TEXT NOT NULL,
                        `series_id` TEXT NOT NULL,
                        `season_id` TEXT NOT NULL,
                        `season_number` INTEGER NOT NULL,
                        `episode_number` INTEGER NOT NULL,
                        `title` TEXT,
                        `overview` TEXT,
                        `still_url` TEXT,
                        `air_date` INTEGER,
                        `runtime_minutes` INTEGER,
                        `file_id` TEXT,
                        `watched` INTEGER NOT NULL,
                        `watch_position_ms` INTEGER NOT NULL,
                        `watch_duration_ms` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`series_id`) REFERENCES `series`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`season_id`) REFERENCES `seasons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_episodes_series_id_season_number_episode_number` ON `episodes` (`series_id`, `season_number`, `episode_number`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_episodes_watched_updated_at` ON `episodes` (`watched`, `updated_at`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_episodes_season_id` ON `episodes` (`season_id`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `episode_files` (
                        `id` TEXT NOT NULL,
                        `episode_id` TEXT NOT NULL,
                        `file_id` TEXT NOT NULL,
                        `quality` TEXT,
                        `language` TEXT,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`episode_id`) REFERENCES `episodes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_episode_files_episode_id` ON `episode_files` (`episode_id`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watchlist` (
                        `series_id` TEXT NOT NULL,
                        `added_at` INTEGER NOT NULL,
                        `notify_new_episodes` INTEGER NOT NULL,
                        PRIMARY KEY(`series_id`),
                        FOREIGN KEY(`series_id`) REFERENCES `series`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rss_series_rules` (
                        `series_id` TEXT NOT NULL,
                        `allowed_days_csv` TEXT NOT NULL,
                        `blocked_groups_csv` TEXT NOT NULL,
                        PRIMARY KEY(`series_id`),
                        FOREIGN KEY(`series_id`) REFERENCES `series`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tmdb_cache` (
                        `tmdb_id` INTEGER NOT NULL,
                        `payload_json` TEXT NOT NULL,
                        `cached_at` INTEGER NOT NULL,
                        PRIMARY KEY(`tmdb_id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subtitle_offsets` (
                        `file_hash` TEXT NOT NULL,
                        `offset_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`file_hash`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `continue_watching_hidden` (
                        `episode_id` TEXT NOT NULL,
                        `hidden_until_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`episode_id`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
