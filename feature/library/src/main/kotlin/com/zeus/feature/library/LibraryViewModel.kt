package com.zeus.feature.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.model.UiState
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class LibraryFilterState(
    val query: String = "",
    val providerFilter: DebridProviderType? = null,
    val statusFilter: TorrentStatus? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val debridRepository: DebridRepository,
    private val transferRepository: TransferRepository,
) : ViewModel() {

    private val _filterState = MutableStateFlow(LibraryFilterState())
    val filterState: StateFlow<LibraryFilterState> = _filterState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    val pagedTorrents: Flow<PagingData<Torrent>> = _filterState
        .debounce(180L)
        .flatMapLatest { filter ->
            debridRepository.pagedLibrary(
                query = filter.query,
                providerFilter = filter.providerFilter,
                statusFilter = filter.statusFilter,
            )
        }
        .cachedIn(viewModelScope)

    fun setQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun setProviderFilter(provider: DebridProviderType?) {
        _filterState.value = _filterState.value.copy(providerFilter = provider)
    }

    fun setStatusFilter(status: TorrentStatus?) {
        _filterState.value = _filterState.value.copy(statusFilter = status)
    }

    fun syncLibrary() {
        viewModelScope.launch {
            debridRepository.syncActiveAccountTorrents().onSuccess { count ->
                _messages.tryEmit("Library synced ($count items)")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Sync failed")
            }
        }
    }

    fun observeDetails(torrentId: String): StateFlow<UiState<Torrent>> =
        debridRepository.observeTorrentById(torrentId)
            .map { torrent ->
                if (torrent == null) UiState.Empty("details") else UiState.Success(torrent)
            }
            .catch { err -> emit(UiState.Error(err.message ?: "Error loading details", err)) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = UiState.Loading,
            )

    fun streamFile(
        torrent: Torrent,
        fileId: String?,
        onPlayableUrl: (url: String, title: String, resumeMs: Long) -> Unit,
    ) {
        viewModelScope.launch {
            debridRepository.resolvePlayableLink(torrent.id, fileId).onSuccess { url ->
                val title = torrent.files.firstOrNull { it.id == fileId }?.name ?: torrent.title
                onPlayableUrl(url, title, torrent.resumePositionMs)
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Unable to resolve stream URL")
            }
        }
    }

    fun downloadFile(torrent: Torrent, fileId: String?) {
        viewModelScope.launch {
            debridRepository.resolvePlayableLink(torrent.id, fileId).onSuccess { url ->
                val title = torrent.files.firstOrNull { it.id == fileId }?.name ?: torrent.title
                transferRepository.enqueueDownload(
                    title = title,
                    sourceUrl = url,
                    providerType = torrent.providerType,
                    accountId = torrent.accountId,
                    torrentId = torrent.id,
                ).onSuccess {
                    _messages.tryEmit("Queued download: $title")
                }
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Unable to resolve download URL")
            }
        }
    }

    fun resolveLinkForCopy(torrentId: String, fileId: String?, onUrl: (String) -> Unit) {
        viewModelScope.launch {
            debridRepository.resolvePlayableLink(torrentId, fileId).onSuccess { url ->
                onUrl(url)
                _messages.tryEmit("Direct link copied")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Unable to resolve link")
            }
        }
    }
}
