package com.zeus.core.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.repository.AccountRepository
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class DebridCacheSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val accountRepository: AccountRepository,
    private val debridRepository: DebridRepository,
    private val transferRepository: TransferRepository,
    private val settingsRepository: SettingsRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = settingsRepository.settings.first()
        val activeAccount = accountRepository.observeActiveAccount().first()
            ?: return Result.success()

        val previousIds = debridRepository.observeRecentTorrents(50)
            .first()
            .filter { it.status == TorrentStatus.CACHED }
            .map { it.id }
            .toSet()

        debridRepository.syncActiveAccountTorrents()

        if (settings.autoDownloadOnCached) {
            val nowCached = debridRepository.observeRecentTorrents(50)
                .first()
                .filter { it.status == TorrentStatus.CACHED && it.id !in previousIds }

            nowCached.forEach { torrent ->
                val link = debridRepository.resolvePlayableLink(torrent.id).getOrNull()
                if (!link.isNullOrBlank()) {
                    transferRepository.enqueueDownload(
                        title = torrent.title,
                        sourceUrl = link,
                        providerType = activeAccount.providerType,
                        accountId = activeAccount.id,
                        torrentId = torrent.id,
                    )
                }
            }
        }
        return Result.success()
    }
}
