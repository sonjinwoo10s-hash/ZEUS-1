package com.zeus.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadChunkDao {
    @Query("SELECT * FROM download_chunks WHERE transferId = :transferId ORDER BY chunkIndex ASC")
    suspend fun getByTransfer(transferId: String): List<DownloadChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(chunks: List<DownloadChunkEntity>)

    @Query("UPDATE download_chunks SET downloadedBytes = :downloadedBytes, completed = :completed WHERE id = :id")
    suspend fun updateChunkProgress(id: String, downloadedBytes: Long, completed: Boolean)

    @Query("DELETE FROM download_chunks WHERE transferId = :transferId")
    suspend fun deleteByTransfer(transferId: String)
}

@Dao
interface DownloadTelemetryDao {
    @Query("SELECT * FROM download_telemetry ORDER BY completedAtEpochMs DESC LIMIT 100")
    fun observeRecent(): Flow<List<DownloadTelemetryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DownloadTelemetryEntity)

    @Query(
        """
        DELETE FROM download_telemetry
        WHERE id NOT IN (
            SELECT id FROM download_telemetry ORDER BY completedAtEpochMs DESC LIMIT 100
        )
        """,
    )
    suspend fun trimOldEntries()

    @Transaction
    suspend fun recordAndTrim(item: DownloadTelemetryEntity) {
        insert(item)
        trimOldEntries()
    }
}

@Dao
interface SeriesDao {
    @Query("SELECT * FROM series ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<SeriesEntity>>

    @Query("SELECT * FROM series WHERE id = :seriesId LIMIT 1")
    fun observeById(seriesId: String): Flow<SeriesEntity?>

    @Query("SELECT * FROM series WHERE id = :seriesId LIMIT 1")
    suspend fun getById(seriesId: String): SeriesEntity?

    @Query("SELECT * FROM series WHERE tmdb_id = :tmdbId LIMIT 1")
    suspend fun getByTmdbId(tmdbId: Int): SeriesEntity?

    @Query("SELECT * FROM series")
    suspend fun getAllOnce(): List<SeriesEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SeriesEntity)

    @Query("DELETE FROM series WHERE id = :seriesId")
    suspend fun deleteById(seriesId: String)

    @Query(
        """
        UPDATE series
        SET preferred_speed = COALESCE(:speed, preferred_speed),
            preferred_audio_lang = COALESCE(:audioLang, preferred_audio_lang),
            updated_at = :updatedAt
        WHERE id = :seriesId
        """,
    )
    suspend fun updatePlaybackPrefs(
        seriesId: String,
        speed: Float?,
        audioLang: String?,
        updatedAt: Long,
    )
}

@Dao
interface SeasonDao {
    @Query("SELECT * FROM seasons WHERE series_id = :seriesId ORDER BY season_number ASC")
    fun observeBySeries(seriesId: String): Flow<List<SeasonEntity>>

    @Query("SELECT * FROM seasons WHERE series_id = :seriesId AND season_number = :seasonNumber LIMIT 1")
    suspend fun getBySeriesAndNumber(seriesId: String, seasonNumber: Int): SeasonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SeasonEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SeasonEntity)
}

@Dao
interface EpisodeDao {
    @Query(
        """
        SELECT * FROM episodes
        WHERE series_id = :seriesId
          AND (:seasonNumber IS NULL OR season_number = :seasonNumber)
        ORDER BY season_number ASC, episode_number ASC
        """,
    )
    fun observeBySeries(seriesId: String, seasonNumber: Int?): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes")
    fun observeAll(): Flow<List<EpisodeEntity>>

    @Query(
        """
        SELECT * FROM episodes
        WHERE series_id = :seriesId AND season_number = :seasonNumber AND episode_number = :episodeNumber
        LIMIT 1
        """,
    )
    fun observeSingle(seriesId: String, seasonNumber: Int, episodeNumber: Int): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episodes WHERE id = :episodeId LIMIT 1")
    suspend fun getById(episodeId: String): EpisodeEntity?

    @Query("SELECT * FROM episodes WHERE series_id = :seriesId ORDER BY season_number ASC, episode_number ASC")
    suspend fun getBySeriesOnce(seriesId: String): List<EpisodeEntity>

    @Query(
        """
        SELECT * FROM episodes
        WHERE watched = 0
          AND air_date IS NOT NULL
          AND air_date BETWEEN :startMs AND :endMs
        ORDER BY air_date ASC
        """,
    )
    fun observeUpcomingBetween(startMs: Long, endMs: Long): Flow<List<EpisodeEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM episodes
        WHERE air_date IS NOT NULL
          AND air_date BETWEEN :dayStartMs AND :dayEndMs
        """,
    )
    fun observeCountAiringBetween(dayStartMs: Long, dayEndMs: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EpisodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: EpisodeEntity)

    @Query("UPDATE episodes SET watched = :watched, updated_at = :updatedAt WHERE id = :episodeId")
    suspend fun markWatched(episodeId: String, watched: Boolean, updatedAt: Long)

    @Query("UPDATE episodes SET watched = :watched, updated_at = :updatedAt WHERE id IN (:episodeIds)")
    suspend fun markWatchedBatch(episodeIds: List<String>, watched: Boolean, updatedAt: Long)

    @Query("UPDATE episodes SET file_id = NULL, updated_at = :updatedAt WHERE id = :episodeId")
    suspend fun unlinkFile(episodeId: String, updatedAt: Long)

    @Query(
        """
        UPDATE episodes
        SET watch_position_ms = :positionMs,
            watch_duration_ms = :durationMs,
            watched = :watched,
            updated_at = :updatedAt
        WHERE id = :episodeId
        """,
    )
    suspend fun updateWatchProgress(
        episodeId: String,
        positionMs: Long,
        durationMs: Long,
        watched: Boolean,
        updatedAt: Long,
    )
}

@Dao
interface EpisodeFileDao {
    @Query("SELECT * FROM episode_files WHERE episode_id = :episodeId")
    suspend fun getByEpisode(episodeId: String): List<EpisodeFileEntity>

    @Query("SELECT * FROM episode_files")
    fun observeAll(): Flow<List<EpisodeFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: EpisodeFileEntity)

    @Query("DELETE FROM episode_files WHERE episode_id = :episodeId")
    suspend fun deleteByEpisode(episodeId: String)
}

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlist")
    suspend fun getAllOnce(): List<WatchlistEntity>

    @Query("SELECT * FROM watchlist WHERE series_id = :seriesId LIMIT 1")
    suspend fun getBySeriesId(seriesId: String): WatchlistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchlistEntity)

    @Query("UPDATE watchlist SET notify_new_episodes = :enabled WHERE series_id = :seriesId")
    suspend fun setNotify(seriesId: String, enabled: Boolean)

    @Query("DELETE FROM watchlist WHERE series_id = :seriesId")
    suspend fun deleteBySeriesId(seriesId: String)
}

@Dao
interface RssSeriesRuleDao {
    @Query("SELECT * FROM rss_series_rules WHERE series_id = :seriesId LIMIT 1")
    suspend fun getBySeriesId(seriesId: String): RssSeriesRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RssSeriesRuleEntity)
}

@Dao
interface TmdbCacheDao {
    @Query("SELECT * FROM tmdb_cache WHERE tmdb_id = :tmdbId LIMIT 1")
    suspend fun getByTmdbId(tmdbId: Int): TmdbCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TmdbCacheEntity)
}

@Dao
interface SubtitleOffsetDao {
    @Query("SELECT offset_ms FROM subtitle_offsets WHERE file_hash = :fileHash LIMIT 1")
    suspend fun getOffset(fileHash: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SubtitleOffsetEntity)
}

@Dao
interface ContinueWatchingHiddenDao {
    @Query("SELECT * FROM continue_watching_hidden WHERE hidden_until_ms > :nowMs")
    fun observeActiveHidden(nowMs: Long): Flow<List<ContinueWatchingHiddenEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ContinueWatchingHiddenEntity)

    @Query("DELETE FROM continue_watching_hidden WHERE episode_id = :episodeId")
    suspend fun unhide(episodeId: String)
}
