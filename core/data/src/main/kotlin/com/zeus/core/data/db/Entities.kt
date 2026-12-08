package com.zeus.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.DownloadSessionTelemetry
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.EpisodeFile
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.Season
import com.zeus.core.domain.model.Series
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentFile
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.model.TransferItem
import com.zeus.core.domain.model.TransferStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["providerType"]),
        Index(value = ["isActive"]),
    ],
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val providerType: String,
    val username: String,
    val email: String,
    val isPremium: Boolean,
    val premiumExpiresEpochMs: Long?,
    val points: Long,
    val storageUsedBytes: Long,
    val storageTotalBytes: Long,
    val isActive: Boolean,
    val lastSyncedEpochMs: Long,
)

@Entity(
    tableName = "torrents",
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["providerType"]),
        Index(value = ["status"]),
        Index(value = ["addedAtEpochMs"]),
        Index(value = ["title"]),
    ],
)
data class TorrentEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val providerType: String,
    val title: String,
    val infoHash: String,
    val sizeBytes: Long,
    val progress: Float,
    val status: String,
    val speedBytesPerSec: Long,
    val seeders: Int,
    val addedAtEpochMs: Long,
    val filesJson: String,
    val primaryDownloadLink: String?,
    val resumePositionMs: Long,
)

@Entity(
    tableName = "transfers",
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["status"]),
        Index(value = ["createdAtEpochMs"]),
        Index(value = ["torrentId"]),
    ],
)
data class TransferEntity(
    @PrimaryKey val id: String,
    val torrentId: String?,
    val accountId: String,
    val providerType: String,
    val title: String,
    val sourceUrl: String,
    val localUri: String?,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val status: String,
    val errorMessage: String?,
    val workRequestId: String?,
    val isAutoDownloaded: Boolean = false,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "download_chunks",
    foreignKeys = [
        ForeignKey(
            entity = TransferEntity::class,
            parentColumns = ["id"],
            childColumns = ["transferId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["transferId"])],
)
data class DownloadChunkEntity(
    @PrimaryKey val id: String,
    val transferId: String,
    val chunkIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long,
    val completed: Boolean,
)

@Entity(
    tableName = "download_telemetry",
    indices = [Index(value = ["completedAtEpochMs"])],
)
data class DownloadTelemetryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val providerType: String,
    val fileSizeBytes: Long,
    val avgSpeedBytesPerSec: Long,
    val connectionsUsed: Int,
    val durationMs: Long,
    val completedAtEpochMs: Long,
)

@Entity(tableName = "series")
data class SeriesEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "tmdb_id") val tmdbId: Int? = null,
    val title: String,
    @ColumnInfo(name = "original_title") val originalTitle: String? = null,
    val year: Int? = null,
    @ColumnInfo(name = "poster_url") val posterUrl: String? = null,
    @ColumnInfo(name = "backdrop_url") val backdropUrl: String? = null,
    val overview: String? = null,
    val genres: String? = null,
    val status: String? = null,
    val network: String? = null,
    @ColumnInfo(name = "total_seasons") val totalSeasons: Int? = null,
    @ColumnInfo(name = "total_episodes") val totalEpisodes: Int? = null,
    @ColumnInfo(name = "cast_top5") val castTop5: String? = null,
    @ColumnInfo(name = "imdb_id") val imdbId: String? = null,
    @ColumnInfo(name = "tvdb_id") val tvdbId: Int? = null,
    @ColumnInfo(name = "preferred_speed") val preferredSpeed: Float = 1.0f,
    @ColumnInfo(name = "preferred_audio_lang") val preferredAudioLang: String? = null,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "seasons",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["series_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["series_id", "season_number"], unique = true),
    ],
)
data class SeasonEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "series_id") val seriesId: String,
    @ColumnInfo(name = "season_number") val seasonNumber: Int,
    val title: String? = null,
    @ColumnInfo(name = "poster_url") val posterUrl: String? = null,
    @ColumnInfo(name = "episode_count") val episodeCount: Int? = null,
    @ColumnInfo(name = "air_date") val airDate: Long? = null,
)

@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["series_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SeasonEntity::class,
            parentColumns = ["id"],
            childColumns = ["season_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["series_id", "season_number", "episode_number"], unique = true),
        Index(value = ["watched", "updated_at"]),
        Index(value = ["season_id"]),
    ],
)
data class EpisodeEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "series_id") val seriesId: String,
    @ColumnInfo(name = "season_id") val seasonId: String,
    @ColumnInfo(name = "season_number") val seasonNumber: Int,
    @ColumnInfo(name = "episode_number") val episodeNumber: Int,
    val title: String? = null,
    val overview: String? = null,
    @ColumnInfo(name = "still_url") val stillUrl: String? = null,
    @ColumnInfo(name = "air_date") val airDate: Long? = null,
    @ColumnInfo(name = "runtime_minutes") val runtimeMinutes: Int? = null,
    @ColumnInfo(name = "file_id") val fileId: String? = null,
    val watched: Boolean = false,
    @ColumnInfo(name = "watch_position_ms") val watchPositionMs: Long = 0L,
    @ColumnInfo(name = "watch_duration_ms") val watchDurationMs: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "episode_files",
    foreignKeys = [
        ForeignKey(
            entity = EpisodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["episode_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["episode_id"])],
)
data class EpisodeFileEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "episode_id") val episodeId: String,
    @ColumnInfo(name = "file_id") val fileId: String,
    val quality: String? = null,
    val language: String? = null,
)

@Entity(
    tableName = "watchlist",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["series_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WatchlistEntity(
    @PrimaryKey @ColumnInfo(name = "series_id") val seriesId: String,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "notify_new_episodes") val notifyNewEpisodes: Boolean = true,
)

@Entity(
    tableName = "rss_series_rules",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["series_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RssSeriesRuleEntity(
    @PrimaryKey @ColumnInfo(name = "series_id") val seriesId: String,
    @ColumnInfo(name = "allowed_days_csv") val allowedDaysCsv: String = "",
    @ColumnInfo(name = "blocked_groups_csv") val blockedGroupsCsv: String = "",
)

@Entity(tableName = "tmdb_cache")
data class TmdbCacheEntity(
    @PrimaryKey @ColumnInfo(name = "tmdb_id") val tmdbId: Int,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "cached_at") val cachedAtEpochMs: Long,
)

@Entity(tableName = "subtitle_offsets")
data class SubtitleOffsetEntity(
    @PrimaryKey @ColumnInfo(name = "file_hash") val fileHash: String,
    @ColumnInfo(name = "offset_ms") val offsetMs: Long,
)

@Entity(tableName = "continue_watching_hidden")
data class ContinueWatchingHiddenEntity(
    @PrimaryKey @ColumnInfo(name = "episode_id") val episodeId: String,
    @ColumnInfo(name = "hidden_until_ms") val hiddenUntilMs: Long,
)

private val entityJson = Json { ignoreUnknownKeys = true }

fun AccountEntity.toDomain(): Account = Account(
    id = id,
    providerType = DebridProviderType.entries.firstOrNull { it.name == providerType }
        ?: DebridProviderType.MOCK,
    username = username,
    email = email,
    isPremium = isPremium,
    premiumExpiresEpochMs = premiumExpiresEpochMs,
    points = points,
    storageUsedBytes = storageUsedBytes,
    storageTotalBytes = storageTotalBytes,
    isActive = isActive,
    lastSyncedEpochMs = lastSyncedEpochMs,
)

fun Account.toEntity(): AccountEntity = AccountEntity(
    id = id,
    providerType = providerType.name,
    username = username,
    email = email,
    isPremium = isPremium,
    premiumExpiresEpochMs = premiumExpiresEpochMs,
    points = points,
    storageUsedBytes = storageUsedBytes,
    storageTotalBytes = storageTotalBytes,
    isActive = isActive,
    lastSyncedEpochMs = lastSyncedEpochMs,
)

fun TorrentEntity.toDomain(): Torrent {
    val parsedFiles = runCatching {
        entityJson.decodeFromString<List<TorrentFile>>(filesJson)
    }.getOrDefault(emptyList())
    return Torrent(
        id = id,
        accountId = accountId,
        providerType = DebridProviderType.entries.firstOrNull { it.name == providerType }
            ?: DebridProviderType.MOCK,
        title = title,
        infoHash = infoHash,
        sizeBytes = sizeBytes,
        progress = progress,
        status = TorrentStatus.entries.firstOrNull { it.name == status } ?: TorrentStatus.QUEUED,
        speedBytesPerSec = speedBytesPerSec,
        seeders = seeders,
        addedAtEpochMs = addedAtEpochMs,
        files = parsedFiles,
        primaryDownloadLink = primaryDownloadLink,
        resumePositionMs = resumePositionMs,
    )
}

fun Torrent.toEntity(existingResumeMs: Long = resumePositionMs): TorrentEntity = TorrentEntity(
    id = id,
    accountId = accountId,
    providerType = providerType.name,
    title = title,
    infoHash = infoHash,
    sizeBytes = sizeBytes,
    progress = progress,
    status = status.name,
    speedBytesPerSec = speedBytesPerSec,
    seeders = seeders,
    addedAtEpochMs = addedAtEpochMs,
    filesJson = entityJson.encodeToString(files),
    primaryDownloadLink = primaryDownloadLink,
    resumePositionMs = maxOf(resumePositionMs, existingResumeMs),
)

fun TransferEntity.toDomain(): TransferItem = TransferItem(
    id = id,
    torrentId = torrentId,
    accountId = accountId,
    providerType = DebridProviderType.entries.firstOrNull { it.name == providerType }
        ?: DebridProviderType.MOCK,
    title = title,
    sourceUrl = sourceUrl,
    localUri = localUri,
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    speedBytesPerSec = speedBytesPerSec,
    status = TransferStatus.entries.firstOrNull { it.name == status } ?: TransferStatus.PENDING,
    errorMessage = errorMessage,
    workRequestId = workRequestId,
    isAutoDownloaded = isAutoDownloaded,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun TransferItem.toEntity(): TransferEntity = TransferEntity(
    id = id,
    torrentId = torrentId,
    accountId = accountId,
    providerType = providerType.name,
    title = title,
    sourceUrl = sourceUrl,
    localUri = localUri,
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    speedBytesPerSec = speedBytesPerSec,
    status = status.name,
    errorMessage = errorMessage,
    workRequestId = workRequestId,
    isAutoDownloaded = isAutoDownloaded,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun DownloadTelemetryEntity.toDomain(): DownloadSessionTelemetry = DownloadSessionTelemetry(
    id = id,
    title = title,
    providerType = DebridProviderType.entries.firstOrNull { it.name == providerType }
        ?: DebridProviderType.MOCK,
    fileSizeBytes = fileSizeBytes,
    avgSpeedBytesPerSec = avgSpeedBytesPerSec,
    connectionsUsed = connectionsUsed,
    durationMs = durationMs,
    completedAtEpochMs = completedAtEpochMs,
)

fun SeriesEntity.toDomain(
    watchedEpisodes: Int = 0,
    actualTotalEpisodes: Int? = null,
    watchlist: WatchlistEntity? = null,
): Series = Series(
    id = id,
    tmdbId = tmdbId,
    title = title,
    originalTitle = originalTitle,
    year = year,
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    overview = overview,
    genres = genres?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty(),
    status = status,
    network = network,
    totalSeasons = totalSeasons ?: 0,
    totalEpisodes = actualTotalEpisodes ?: totalEpisodes ?: 0,
    watchedEpisodes = watchedEpisodes,
    inWatchlist = watchlist != null,
    notifyNewEpisodes = watchlist?.notifyNewEpisodes ?: true,
    castTop5 = castTop5?.split("|")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty(),
    imdbId = imdbId,
    tvdbId = tvdbId,
    preferredSpeed = preferredSpeed,
    preferredAudioLang = preferredAudioLang,
    addedAtEpochMs = addedAt,
    updatedAtEpochMs = updatedAt,
)

fun SeasonEntity.toDomain(): Season = Season(
    id = id,
    seriesId = seriesId,
    seasonNumber = seasonNumber,
    title = title,
    posterUrl = posterUrl,
    episodeCount = episodeCount ?: 0,
    airDateEpochMs = airDate,
)

fun EpisodeEntity.toDomain(files: List<EpisodeFile> = emptyList()): Episode = Episode(
    id = id,
    seriesId = seriesId,
    seasonId = seasonId,
    seasonNumber = seasonNumber,
    episodeNumber = episodeNumber,
    title = title,
    overview = overview,
    stillUrl = stillUrl,
    airDateEpochMs = airDate,
    runtimeMinutes = runtimeMinutes,
    fileId = fileId,
    watched = watched,
    watchPositionMs = watchPositionMs,
    watchDurationMs = watchDurationMs,
    updatedAtEpochMs = updatedAt,
    files = files,
)

fun EpisodeFileEntity.toDomain(): EpisodeFile = EpisodeFile(
    id = id,
    episodeId = episodeId,
    fileId = fileId,
    quality = quality,
    language = language,
)

fun RssSeriesRuleEntity.toDomain(): RssSeriesRule = RssSeriesRule(
    seriesId = seriesId,
    allowedDaysCsv = allowedDaysCsv,
    blockedGroupsCsv = blockedGroupsCsv,
)
