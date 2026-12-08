package com.zeus.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.zeus.core.data.db.AccountDao
import com.zeus.core.data.db.DownloadChunkDao
import com.zeus.core.data.db.DownloadTelemetryDao
import com.zeus.core.data.db.TorrentDao
import com.zeus.core.data.db.TransferDao
import com.zeus.core.data.db.toDomain
import com.zeus.core.data.db.toEntity
import com.zeus.core.data.download.DownloadSpeedTracker
import com.zeus.core.data.parser.EpisodeParser
import com.zeus.core.data.worker.ZeusDownloadWorker
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.DownloadSessionTelemetry
import com.zeus.core.domain.model.DownloadTelemetrySnapshot
import com.zeus.core.domain.model.DuplicateFileEntry
import com.zeus.core.domain.model.DuplicateFileGroup
import com.zeus.core.domain.model.RecheckSummary
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.model.TransferItem
import com.zeus.core.domain.model.TransferStatus
import com.zeus.core.domain.model.ZeusSettings
import com.zeus.core.domain.repository.AccountRepository
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import com.zeus.core.network.provider.DebridProviderRegistry
import com.zeus.core.network.security.KeystoreSecretVault
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<ZeusSettings>,
    private val json: Json,
) : SettingsRepository {

    override val settings: Flow<ZeusSettings> = dataStore.data

    override suspend fun update(transform: (ZeusSettings) -> ZeusSettings) {
        dataStore.updateData(transform)
    }

    override suspend fun exportJson(): String {
        val current = dataStore.data.first()
        return json.encodeToString(current)
    }

    override suspend fun importJson(rawJson: String): Result<ZeusSettings> = runCatching {
        val parsed = json.decodeFromString<ZeusSettings>(rawJson)
        dataStore.updateData { parsed }
        parsed
    }
}

@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val registry: DebridProviderRegistry,
    private val secretVault: KeystoreSecretVault,
    private val settingsRepository: SettingsRepository,
) : AccountRepository {

    override fun observeAccounts(): Flow<List<Account>> =
        accountDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeActiveAccount(): Flow<Account?> =
        accountDao.observeActive().map { it?.toDomain() }

    override suspend fun addOrUpdateAccount(credentials: Credentials): Result<Account> {
        val provider = registry.get(credentials.providerType)
        return provider.login(credentials).onSuccess { account ->
            accountDao.clearActiveFlags()
            accountDao.upsert(account.copy(isActive = true).toEntity())
            settingsRepository.update { it.copy(activeAccountId = account.id) }
        }
    }

    override suspend fun switchActiveAccount(accountId: String): Result<Unit> = runCatching {
        val target = accountDao.getById(accountId) ?: error("Account not found")
        val secret = secretVault.getSecret(accountId).orEmpty()
        secretVault.setActiveSessionToken(secret)
        accountDao.switchActive(target.id)
        settingsRepository.update { it.copy(activeAccountId = target.id) }
    }

    override suspend fun refreshActiveAccountInfo(): Result<Account> = runCatching {
        val active = accountDao.getActive()?.toDomain() ?: error("No active account")
        if (active.providerType != DebridProviderType.MOCK) {
            val secret = secretVault.getSecret(active.id).orEmpty()
            secretVault.setActiveSessionToken(secret)
        }
        val info = registry.get(active.providerType).accountInfo().getOrThrow()
        val updated = active.copy(
            username = info.username.ifBlank { active.username },
            email = info.email.ifBlank { active.email },
            isPremium = info.isPremium,
            premiumExpiresEpochMs = info.premiumExpiresEpochMs,
            points = info.points,
            storageUsedBytes = info.storageUsedBytes,
            storageTotalBytes = info.storageTotalBytes,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
        accountDao.upsert(updated.toEntity())
        updated
    }

    override suspend fun removeAccount(accountId: String): Result<Unit> = runCatching {
        secretVault.removeSecret(accountId)
        accountDao.deleteById(accountId)
        val remaining = accountDao.observeAll().first()
        if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
            switchActiveAccount(remaining.first().id)
        }
    }

    override suspend fun enableSandboxAccount(): Result<Account> =
        addOrUpdateAccount(
            Credentials(
                providerType = DebridProviderType.MOCK,
                apiKey = "olympus_sandbox",
                label = "Zeus Sovereign",
            ),
        )
}

@Singleton
class DebridRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val torrentDao: TorrentDao,
    private val registry: DebridProviderRegistry,
    private val secretVault: KeystoreSecretVault,
    private val transferRepository: TransferRepository,
    private val settingsRepository: SettingsRepository,
    private val episodeParser: EpisodeParser,
) : DebridRepository {

    override fun observeRecentTorrents(limit: Int): Flow<List<Torrent>> =
        torrentDao.observeRecent(limit).map { items -> items.map { it.toDomain() } }

    override fun observeTorrentById(torrentId: String): Flow<Torrent?> =
        torrentDao.observeById(torrentId).map { it?.toDomain() }

    override fun pagedLibrary(
        query: String,
        providerFilter: DebridProviderType?,
        statusFilter: TorrentStatus?,
    ): Flow<PagingData<Torrent>> = Pager(
        config = PagingConfig(pageSize = 20, enablePlaceholders = false),
        pagingSourceFactory = {
            torrentDao.pagingLibrary(
                query = query.trim(),
                providerType = providerFilter?.name,
                status = statusFilter?.name,
            )
        },
    ).flow.map { pagingData -> pagingData.map { it.toDomain() } }

    private suspend fun resolveAccount(accountId: String?): Account {
        val entity = if (accountId != null) {
            accountDao.getById(accountId)
        } else {
            accountDao.getActive()
        } ?: error("Connect a Debrid account in the Account Hub first")
        if (entity.providerType != DebridProviderType.MOCK.name) {
            secretVault.setActiveSessionToken(secretVault.getSecret(entity.id).orEmpty())
        }
        return entity.toDomain()
    }

    override suspend fun syncActiveAccountTorrents(): Result<Int> = runCatching {
        val account = resolveAccount(null)
        val provider = registry.get(account.providerType)
        val fetched = provider.listTorrents().first()
        val entities = fetched.map { t ->
            val existing = torrentDao.getById(t.id)
            t.copy(accountId = account.id).toEntity(existing?.resumePositionMs ?: 0L)
        }
        torrentDao.upsertAll(entities)
        entities.size
    }

    override suspend fun addMagnet(
        magnet: String,
        accountId: String?,
        autoDownload: Boolean,
    ): Result<Torrent> = runCatching {
        val account = resolveAccount(accountId)
        val provider = registry.get(account.providerType)
        val created = provider.addMagnet(magnet).getOrThrow().copy(accountId = account.id)
        torrentDao.upsert(created.toEntity())
        val shouldAuto = autoDownload && settingsRepository.settings.first().autoDownloadOnCached
        if (shouldAuto && created.status == TorrentStatus.CACHED) {
            val link = created.primaryDownloadLink
                ?: provider.getDownloadLink(created.id).getOrNull()
            if (!link.isNullOrBlank()) {
                transferRepository.enqueueDownload(
                    title = created.title,
                    sourceUrl = link,
                    providerType = account.providerType,
                    accountId = account.id,
                    torrentId = created.id,
                    isAutoDownloaded = false,
                )
            }
        }
        created
    }

    override suspend fun addTorrentFile(
        file: File,
        accountId: String?,
        autoDownload: Boolean,
    ): Result<Torrent> = runCatching {
        val account = resolveAccount(accountId)
        val provider = registry.get(account.providerType)
        val created = provider.addTorrentFile(file).getOrThrow().copy(accountId = account.id)
        torrentDao.upsert(created.toEntity())
        val shouldAuto = autoDownload && settingsRepository.settings.first().autoDownloadOnCached
        if (shouldAuto && created.status == TorrentStatus.CACHED) {
            val link = created.primaryDownloadLink
                ?: provider.getDownloadLink(created.id).getOrNull()
            if (!link.isNullOrBlank()) {
                transferRepository.enqueueDownload(
                    title = created.title,
                    sourceUrl = link,
                    providerType = account.providerType,
                    accountId = account.id,
                    torrentId = created.id,
                    isAutoDownloaded = false,
                )
            }
        }
        created
    }

    override suspend fun unrestrictUrl(url: String, accountId: String?): Result<String> = runCatching {
        val account = resolveAccount(accountId)
        val provider = registry.get(account.providerType)
        provider.unrestrict(url).getOrThrow()
    }

    override suspend fun resolvePlayableLink(torrentId: String, fileId: String?): Result<String> =
        runCatching {
            val torrent = torrentDao.getById(torrentId)?.toDomain()
                ?: error("Torrent not found in library")
            val account = resolveAccount(torrent.accountId)
            val provider = registry.get(account.providerType)

            val fileLink = if (fileId != null) {
                torrent.files.firstOrNull { it.id == fileId }?.downloadUrl
            } else {
                torrent.files.firstOrNull { it.isPlayable }?.downloadUrl
            }
            if (!fileLink.isNullOrBlank()) {
                return@runCatching provider.unrestrict(fileLink).getOrDefault(fileLink)
            }
            val compositeId = if (fileId != null && account.providerType == DebridProviderType.TORBOX) {
                "$torrentId:$fileId"
            } else {
                torrentId
            }
            provider.getDownloadLink(compositeId).getOrElse {
                torrent.primaryDownloadLink ?: throw it
            }
        }

    override suspend fun updateResumePosition(torrentId: String, positionMs: Long) {
        torrentDao.updateResumePosition(torrentId, positionMs)
    }

    override suspend fun findDuplicateGroups(): List<DuplicateFileGroup> {
        val all = torrentDao.getAllOnce().map { it.toDomain() }
        val byKey = all.groupBy { t ->
            val parsed = episodeParser.parse(t.title)
            if (parsed.season != null && parsed.episode != null) {
                "${parsed.title.lowercase().trim()}|s${parsed.season}e${parsed.episode}"
            } else {
                t.infoHash.lowercase().ifBlank { parsed.title.lowercase().trim() }
            }
        }
        return byKey.entries
            .filter { it.value.size > 1 }
            .map { (key, list) ->
                val ranked = list.sortedWith(
                    compareByDescending<Torrent> { qualityRank(episodeParser.parse(it.title).quality) }
                        .thenByDescending { it.sizeBytes },
                )
                val bestId = ranked.first().id
                DuplicateFileGroup(
                    groupKey = key,
                    displayTitle = episodeParser.parse(ranked.first().title).title.ifBlank { ranked.first().title },
                    entries = ranked.map { t ->
                        val parsed = episodeParser.parse(t.title)
                        DuplicateFileEntry(
                            id = t.id,
                            title = t.title,
                            sizeBytes = t.sizeBytes,
                            quality = parsed.quality,
                            source = t.providerType.displayName,
                            keepRecommended = t.id == bestId,
                        )
                    },
                )
            }
    }

    override suspend fun deleteDuplicateFiles(fileIds: List<String>) {
        if (fileIds.isEmpty()) return
        torrentDao.deleteByIds(fileIds)
    }

    override suspend fun bulkRecheckUnavailable(): RecheckSummary {
        val unavailable = torrentDao.getUnavailableOnce().map { it.toDomain() }
        var recovered = 0
        var stillUnavailable = 0
        val account = runCatching { resolveAccount(null) }.getOrNull()
        val provider = account?.let { registry.get(it.providerType) }

        if (provider != null) {
            val remoteList = runCatching { provider.listTorrents().first() }.getOrDefault(emptyList())
            val byHash = remoteList.associateBy { it.infoHash.lowercase() }
            for (local in unavailable) {
                val remote = byHash[local.infoHash.lowercase()]
                if (remote != null && remote.status == TorrentStatus.CACHED) {
                    torrentDao.upsert(remote.copy(accountId = local.accountId).toEntity(local.resumePositionMs))
                    recovered++
                } else {
                    stillUnavailable++
                }
            }
        } else {
            stillUnavailable = unavailable.size
        }
        return RecheckSummary(recoveredCount = recovered, unavailableCount = stillUnavailable)
    }

    private fun qualityRank(quality: String?): Int = when (quality?.lowercase()) {
        "2160p", "4k", "uhd" -> 4
        "1080p" -> 3
        "720p" -> 2
        "480p" -> 1
        else -> 0
    }
}

@Singleton
class TransferRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transferDao: TransferDao,
    private val chunkDao: DownloadChunkDao,
    private val telemetryDao: DownloadTelemetryDao,
    private val speedTracker: DownloadSpeedTracker,
    private val settingsRepository: SettingsRepository,
) : TransferRepository {

    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    override fun observeActiveTransfers(): Flow<List<TransferItem>> =
        transferDao.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeLiveSpeedSnapshot(): Flow<DownloadTelemetrySnapshot> =
        speedTracker.snapshot

    override fun observeSessionTelemetry(): Flow<List<DownloadSessionTelemetry>> =
        telemetryDao.observeRecent().map { list -> list.map { it.toDomain() } }

    override fun pagedTransfers(): Flow<PagingData<TransferItem>> = Pager(
        config = PagingConfig(pageSize = 20, enablePlaceholders = false),
        pagingSourceFactory = { transferDao.pagingAll() },
    ).flow.map { pagingData -> pagingData.map { it.toDomain() } }

    override suspend fun enqueueDownload(
        title: String,
        sourceUrl: String,
        providerType: DebridProviderType,
        accountId: String,
        torrentId: String?,
        isAutoDownloaded: Boolean,
    ): Result<TransferItem> = runCatching {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val item = TransferItem(
            id = id,
            torrentId = torrentId,
            accountId = accountId,
            providerType = providerType,
            title = title,
            sourceUrl = sourceUrl,
            status = TransferStatus.PENDING,
            isAutoDownloaded = isAutoDownloaded,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        transferDao.upsert(item.toEntity())
        enqueueWorkRequest(id)
        item
    }

    override suspend fun pauseTransfer(transferId: String) {
        workManager.cancelUniqueWork(uniqueWorkName(transferId))
        val existing = transferDao.getById(transferId) ?: return
        transferDao.updateProgress(
            id = transferId,
            status = TransferStatus.PAUSED.name,
            downloadedBytes = existing.downloadedBytes,
            totalBytes = existing.totalBytes,
            speedBytesPerSec = 0L,
            localUri = existing.localUri,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun resumeTransfer(transferId: String) {
        val existing = transferDao.getById(transferId) ?: return
        transferDao.updateProgress(
            id = transferId,
            status = TransferStatus.PENDING.name,
            downloadedBytes = existing.downloadedBytes,
            totalBytes = existing.totalBytes,
            speedBytesPerSec = 0L,
            localUri = existing.localUri,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        enqueueWorkRequest(transferId)
    }

    override suspend fun cancelTransfer(transferId: String) {
        workManager.cancelUniqueWork(uniqueWorkName(transferId))
        val existing = transferDao.getById(transferId) ?: return
        chunkDao.deleteByTransfer(transferId)
        File(context.filesDir, "zeus_partial/$transferId.part").delete()
        transferDao.updateProgress(
            id = transferId,
            status = TransferStatus.CANCELLED.name,
            downloadedBytes = existing.downloadedBytes,
            totalBytes = existing.totalBytes,
            speedBytesPerSec = 0L,
            localUri = existing.localUri,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun retryTransfer(transferId: String) = resumeTransfer(transferId)

    override suspend fun clearCompleted() {
        transferDao.clearCompleted()
    }

    private suspend fun enqueueWorkRequest(transferId: String) {
        val settings = settingsRepository.settings.first()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (settings.wifiOnlyDownloads) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresBatteryNotLow(settings.batteryNotLowRequired)
            .build()

        val request = OneTimeWorkRequestBuilder<ZeusDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(ZeusDownloadWorker.KEY_TRANSFER_ID to transferId))
            .addTag(TAG_ZEUS_DOWNLOAD)
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(transferId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    companion object {
        private const val TAG_ZEUS_DOWNLOAD = "zeus_download"
        private fun uniqueWorkName(id: String) = "zeus_dl_$id"
    }
}
