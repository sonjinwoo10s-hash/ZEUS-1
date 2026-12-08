package com.zeus.feature.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.zeus.core.domain.model.DownloadTelemetrySnapshot
import com.zeus.core.domain.model.TransferItem
import com.zeus.core.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class TransfersViewModel @Inject constructor(
    private val transferRepository: TransferRepository,
) : ViewModel() {

    val pagedTransfers: Flow<PagingData<TransferItem>> =
        transferRepository.pagedTransfers().cachedIn(viewModelScope)

    val liveSnapshot: StateFlow<DownloadTelemetrySnapshot> =
        transferRepository.observeLiveSpeedSnapshot()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = DownloadTelemetrySnapshot(),
            )

    fun pause(id: String) {
        viewModelScope.launch { transferRepository.pauseTransfer(id) }
    }

    fun resume(id: String) {
        viewModelScope.launch { transferRepository.resumeTransfer(id) }
    }

    fun cancel(id: String) {
        viewModelScope.launch { transferRepository.cancelTransfer(id) }
    }

    fun retry(id: String) {
        viewModelScope.launch { transferRepository.retryTransfer(id) }
    }

    fun clearCompleted() {
        viewModelScope.launch { transferRepository.clearCompleted() }
    }
}
