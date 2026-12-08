package com.zeus.core.domain.repository

import androidx.paging.PagingData
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.ContinueWatchingItem
import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.DownloadSessionTelemetry
import com.zeus.core.domain.model.DownloadTelemetrySnapshot
import com.zeus.core.domain.model.DuplicateFileGroup
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.ParsedEpisode
import com.zeus.core.domain.model.RecheckSummary
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.Season
import com.zeus.core.domain.model.Series
import com.zeus.core.domain.model.SeriesFilterOption
import com.zeus.core.domain.model.SeriesSortOption
import com.zeus.core.domain.model.TmdbSearchCandidate
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.model.TransferItem
import com.zeus.core.domain.model.UpcomingEpisodeItem
import com.zeus.core.domain.model.ZeusSettings
import java.io.File
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    fun observeAccounts(): Flow<List<Account>>

    fun observeActiveAccount(): Flow<Account?>

    suspend fun addOrUpdateAccount(credentials: Credentials): Result<Account>

    suspend fun switchActiveAccount(accountId: String): Result<Unit>

    suspend fun refreshActiveAccountInfo(): Result<Account>

    suspend fun removeAccount(accountId: String): Result<Unit>

    suspend fun enableSandboxAccount(): Result<Account>
}

interface DebridRepository {
    fun observeRecentTorrents(limit: Int = 20): Flow<List<Torrent>>

    fun observeTorrentById(torrentId: String): Flow<Torrent?>

    fun pagedLibrary(
        query: String,
        providerFilter: DebridProviderType?,
        statusFilter: TorrentStatus?,
    ): Flow<PagingData<Torrent>>

    suspend fun syncActiveAccountTorrents(): Result<Int>

    suspend fun addMagnet(
        magnet: String,
        accountId: String? = null,
        autoDownload: Boolean = true,
    ): Result<Torrent>

    suspend fun addTorrentFile(
        file: File,
        accountId: String? = null,
        autoDownload: Boolean = true,
    ): Result<Torrent>

    suspend fun unrestrictUrl(
        url: String,
        accountId: String? = null,
    ): Result<String>

    suspend fun resolvePlayableLink(
        torrentId: String,
        fileId: String? = null,
    ): Result<String>

    suspend fun updateResumePosition(
        torrentId: String,
        positionMs: Long,
    )

    suspend fun findDuplicateGroups(): List<DuplicateFileGroup>

    suspend fun deleteDuplicateFiles(fileIds: List<String>)

    suspend fun bulkRecheckUnavailable(): RecheckSummary
}

interface TransferRepository {
    fun observeActiveTransfers(): Flow<List<TransferItem>>

    fun observeLiveSpeedSnapshot(): Flow<DownloadTelemetrySnapshot>

    fun observeSessionTelemetry(): Flow<List<DownloadSessionTelemetry>>

    fun pagedTransfers(): Flow<PagingData<TransferItem>>

    suspend fun enqueueDownload(
        title: String,
        sourceUrl: String,
        providerType: DebridProviderType,
        accountId: String,
        torrentId: String? = null,
        isAutoDownloaded: Boolean = false,
    ): Result<TransferItem>

    suspend fun pauseTransfer(transferId: String)

    suspend fun resumeTransfer(transferId: String)

    suspend fun cancelTransfer(transferId: String)

    suspend fun retryTransfer(transferId: String)

    suspend fun clearCompleted()
}

interface SettingsRepository {
    val settings: Flow<ZeusSettings>

    suspend fun update(transform: (ZeusSettings) -> ZeusSettings)

    suspend fun exportJson(): String

    suspend fun importJson(json: String): Result<ZeusSettings>
}

interface SeriesRepository {
    fun observeSeriesGrid(
        query: String,
        sort: SeriesSortOption,
        filter: SeriesFilterOption,
    ): Flow<List<Series>>

    fun observeSeriesById(seriesId: String): Flow<Series?>

    fun observeSeasons(seriesId: String): Flow<List<Season>>

    fun observeEpisodes(seriesId: String, seasonNumber: Int? = null): Flow<List<Episode>>

    fun observeEpisode(seriesId: String, seasonNumber: Int, episodeNumber: Int): Flow<Episode?>

    fun observeContinueWatching(limit: Int = 10): Flow<List<ContinueWatchingItem>>

    fun observeUpcomingCalendar(daysAhead: Int = 30): Flow<List<UpcomingEpisodeItem>>

    fun observeNewEpisodesTodayCount(): Flow<Int>

    suspend fun importParsedFiles(items: List<Pair<String, ParsedEpisode>>): Result<List<Series>>

    suspend fun searchTmdbCandidates(query: String, year: Int? = null): Result<List<TmdbSearchCandidate>>

    suspend fun fixSeriesMatch(seriesId: String, tmdbId: Int): Result<Series>

    suspend fun refreshSeriesMetadata(seriesId: String): Result<Series>

    suspend fun toggleWatchlist(seriesId: String)

    suspend fun setNotifyNewEpisodes(seriesId: String, enabled: Boolean)

    suspend fun markEpisodeWatched(episodeId: String, watched: Boolean)

    suspend fun markEpisodesWatched(episodeIds: List<String>, watched: Boolean)

    suspend fun unlinkEpisodeFile(episodeId: String)

    suspend fun updateEpisodeWatchProgress(
        episodeId: String,
        positionMs: Long,
        durationMs: Long,
        onExit: Boolean = false,
    )

    suspend fun dismissContinueWatching(episodeId: String)

    suspend fun findAdjacentEpisode(
        seriesId: String,
        seasonNumber: Int,
        episodeNumber: Int,
        next: Boolean,
    ): Episode?

    suspend fun resolveEpisodeStreamUrl(episodeId: String): Result<String>

    suspend fun setSeriesPlaybackPrefs(seriesId: String, speed: Float?, audioLang: String?)

    suspend fun getSubtitleOffsetMs(fileHash: String): Long

    suspend fun setSubtitleOffsetMs(fileHash: String, offsetMs: Long)

    suspend fun getRssRule(seriesId: String): RssSeriesRule

    suspend fun saveRssRule(rule: RssSeriesRule)

    suspend fun refreshWatchlistCalendar(): Result<Int>
}

interface RssAutomationRepository {
    suspend fun runRssCheck(): Result<Int>
}
