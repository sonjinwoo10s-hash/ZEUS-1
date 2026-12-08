package com.zeus.core.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
enum class TorrentStatus {
    QUEUED,
    DOWNLOADING,
    CACHING,
    CACHED,
    SEEDING,
    ERROR,
}

@Immutable
@Serializable
data class TorrentFile(
    val id: String,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String = "application/octet-stream",
    val isPlayable: Boolean = false,
    val downloadUrl: String? = null,
)

@Immutable
data class Torrent(
    val id: String,
    val accountId: String,
    val providerType: DebridProviderType,
    val title: String,
    val infoHash: String = "",
    val sizeBytes: Long = 0L,
    val progress: Float = 0f,
    val status: TorrentStatus = TorrentStatus.QUEUED,
    val speedBytesPerSec: Long = 0L,
    val seeders: Int = 0,
    val addedAtEpochMs: Long = 0L,
    val files: List<TorrentFile> = emptyList(),
    val primaryDownloadLink: String? = null,
    val resumePositionMs: Long = 0L,
)
