package com.zeus.core.domain.model

import androidx.compose.runtime.Immutable

@Immutable
enum class TransferStatus {
    PENDING,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

@Immutable
data class TransferItem(
    val id: String,
    val torrentId: String?,
    val accountId: String,
    val providerType: DebridProviderType,
    val title: String,
    val sourceUrl: String,
    val localUri: String? = null,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val movingAvgSpeedBps: Long = 0L,
    val status: TransferStatus = TransferStatus.PENDING,
    val errorMessage: String? = null,
    val workRequestId: String? = null,
    val isAutoDownloaded: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

@Immutable
data class DownloadTelemetrySnapshot(
    val totalSpeedBps: Long = 0L,
    val sessionDownloadedBytes: Long = 0L,
    val perTransferCurrentBps: Map<String, Long> = emptyMap(),
    val perTransferMovingAvgBps: Map<String, Long> = emptyMap(),
    val sparklineBps: List<Long> = emptyList(),
    val activeSocketCount: Int = 0,
    val isNetworkPaused: Boolean = false,
    val isDataSaverActive: Boolean = false,
)

@Immutable
data class DownloadSessionTelemetry(
    val id: String,
    val title: String,
    val providerType: DebridProviderType,
    val fileSizeBytes: Long,
    val avgSpeedBytesPerSec: Long,
    val connectionsUsed: Int,
    val durationMs: Long,
    val completedAtEpochMs: Long,
)
