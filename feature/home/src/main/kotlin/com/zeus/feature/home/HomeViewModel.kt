package com.zeus.feature.home

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.ContinueWatchingItem
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TransferItem
import com.zeus.core.domain.model.UiState
import com.zeus.core.domain.model.ZeusSettings
import com.zeus.core.domain.repository.AccountRepository
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SeriesRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class HomeDashboardData(
    val activeAccount: Account?,
    val accounts: List<Account>,
    val recentTorrents: List<Torrent>,
    val activeTransfers: List<TransferItem>,
    val continueWatching: List<ContinueWatchingItem>,
    val newEpisodesTodayCount: Int,
    val autoDownloadDefault: Boolean,
    val isSyncing: Boolean = false,
)

sealed interface HomeEvent {
    data class ShowMessage(val message: String) : HomeEvent
    data class NavigateToDetails(val torrentId: String) : HomeEvent
    data class PlayContinueWatching(
        val torrentId: String,
        val streamUrl: String,
        val title: String,
        val resumeMs: Long,
        val episodeContext: EpisodeContext,
    ) : HomeEvent

    data object LinkDispatched : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accountRepository: AccountRepository,
    private val debridRepository: DebridRepository,
    private val transferRepository: TransferRepository,
    private val seriesRepository: SeriesRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)
    private val _events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val uiState: StateFlow<UiState<HomeDashboardData>> = combine(
        accountRepository.observeActiveAccount(),
        accountRepository.observeAccounts(),
        debridRepository.observeRecentTorrents(limit = 12),
        transferRepository.observeActiveTransfers(),
        seriesRepository.observeContinueWatching(limit = 10),
        seriesRepository.observeNewEpisodesTodayCount(),
        settingsRepository.settings,
        isSyncing,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val active = values[0] as Account?
        @Suppress("UNCHECKED_CAST")
        val accounts = values[1] as List<Account>
        @Suppress("UNCHECKED_CAST")
        val torrents = values[2] as List<Torrent>
        @Suppress("UNCHECKED_CAST")
        val transfers = values[3] as List<TransferItem>
        @Suppress("UNCHECKED_CAST")
        val continueList = values[4] as List<ContinueWatchingItem>
        val newToday = values[5] as Int
        val settings = values[6] as ZeusSettings
        val syncing = values[7] as Boolean

        UiState.Success(
            HomeDashboardData(
                activeAccount = active,
                accounts = accounts,
                recentTorrents = torrents,
                activeTransfers = transfers,
                continueWatching = continueList,
                newEpisodesTodayCount = newToday,
                autoDownloadDefault = settings.autoDownloadOnCached,
                isSyncing = syncing,
            ),
        ) as UiState<HomeDashboardData>
    }.catch { err ->
        emit(UiState.Error(err.message ?: "Unable to load Olympus dashboard", err))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UiState.Loading,
    )

    fun syncVault() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            val result = debridRepository.syncActiveAccountTorrents()
            isSyncing.value = false
            result.onSuccess { count ->
                _events.tryEmit(HomeEvent.ShowMessage("Synced $count archive items"))
            }.onFailure { err ->
                _events.tryEmit(HomeEvent.ShowMessage(err.message ?: "Sync failed"))
            }
        }
    }

    fun switchAccount(accountId: String) {
        viewModelScope.launch {
            accountRepository.switchActiveAccount(accountId).onSuccess {
                syncVault()
            }.onFailure { err ->
                _events.tryEmit(HomeEvent.ShowMessage(err.message ?: "Failed to switch account"))
            }
        }
    }

    fun dismissContinueWatching(episodeId: String) {
        viewModelScope.launch {
            seriesRepository.dismissContinueWatching(episodeId)
        }
    }

    fun resumeContinueWatching(item: ContinueWatchingItem) {
        viewModelScope.launch {
            seriesRepository.resolveEpisodeStreamUrl(item.episode.id).onSuccess { url ->
                val ep = item.episode
                val code = "S${ep.seasonNumber.toString().padStart(2, '0')}E${ep.episodeNumber.toString().padStart(2, '0')}"
                _events.tryEmit(
                    HomeEvent.PlayContinueWatching(
                        torrentId = ep.fileId?.substringBefore("::").orEmpty(),
                        streamUrl = url,
                        title = "${item.seriesTitle} $code — ${ep.title ?: "Episode"}",
                        resumeMs = ep.watchPositionMs,
                        episodeContext = EpisodeContext(
                            seriesId = ep.seriesId,
                            seriesTitle = item.seriesTitle,
                            seasonNumber = ep.seasonNumber,
                            episodeNumber = ep.episodeNumber,
                            episodeId = ep.id,
                            episodeTitle = ep.title,
                            fileHash = ep.fileId ?: ep.id,
                        ),
                    ),
                )
            }.onFailure { err ->
                _events.tryEmit(HomeEvent.ShowMessage(err.message ?: "No playable source for this episode"))
            }
        }
    }

    fun submitLink(input: String, accountId: String?, autoDownload: Boolean) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) {
            _events.tryEmit(HomeEvent.ShowMessage("Enter a magnet link or HTTP(S) URL"))
            return
        }
        viewModelScope.launch {
            isSyncing.value = true
            if (trimmed.startsWith("magnet:", ignoreCase = true) || trimmed.matches(Regex("^[a-fA-F0-9]{32,40}$"))) {
                val magnet = if (trimmed.startsWith("magnet:", ignoreCase = true)) {
                    trimmed
                } else {
                    "magnet:?xt=urn:btih:$trimmed"
                }
                debridRepository.addMagnet(magnet, accountId, autoDownload).onSuccess { created ->
                    _events.tryEmit(HomeEvent.ShowMessage("Dispatched: ${created.title}"))
                    _events.tryEmit(HomeEvent.LinkDispatched)
                }.onFailure { err ->
                    _events.tryEmit(HomeEvent.ShowMessage(err.message ?: "Failed to add magnet"))
                }
            } else {
                val account = accountRepository.observeActiveAccount().first()
                if (account == null) {
                    _events.tryEmit(HomeEvent.ShowMessage("Connect an account first"))
                } else {
                    debridRepository.unrestrictUrl(trimmed, accountId ?: account.id).onSuccess { direct ->
                        if (autoDownload) {
                            transferRepository.enqueueDownload(
                                title = trimmed.substringAfterLast('/').ifBlank { "ZEUS Download" },
                                sourceUrl = direct,
                                providerType = account.providerType,
                                accountId = account.id,
                            )
                        }
                        _events.tryEmit(HomeEvent.ShowMessage("Unrestricted link ready"))
                        _events.tryEmit(HomeEvent.LinkDispatched)
                    }.onFailure { err ->
                        _events.tryEmit(HomeEvent.ShowMessage(err.message ?: "Unrestrict failed"))
                    }
                }
            }
            isSyncing.value = false
        }
    }

    fun submitTorrentUri(uri: Uri, accountId: String?, autoDownload: Boolean) {
        viewModelScope.launch {
            isSyncing.value = true
            val tempFile = withContext(Dispatchers.IO) {
                val outFile = File(context.cacheDir, "upload_${System.currentTimeMillis()}.torrent")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                outFile
            }
            debridRepository.addTorrentFile(tempFile, accountId, autoDownload).onSuccess { created ->
                _events.tryEmit(HomeEvent.ShowMessage("Uploaded: ${created.title}"))
                _events.tryEmit(HomeEvent.LinkDispatched)
            }.onFailure { err ->
                _events.tryEmit(HomeEvent.ShowMessage(err.message ?: "Torrent upload failed"))
            }
            tempFile.delete()
            isSyncing.value = false
        }
    }
}
