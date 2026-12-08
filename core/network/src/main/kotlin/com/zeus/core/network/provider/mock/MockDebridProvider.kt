package com.zeus.core.network.provider.mock

import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.AccountInfo
import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentFile
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.provider.DebridProvider
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Deterministic sandbox provider for UI testing and instant exploration without paid API keys.
 */
@Singleton
class MockDebridProvider @Inject constructor() : DebridProvider {

    override val providerType: DebridProviderType = DebridProviderType.MOCK

    private val items = MutableStateFlow(seedTorrents())

    override suspend fun login(credentials: Credentials): Result<Account> = Result.success(
        Account(
            id = "mock_olympus_1",
            providerType = DebridProviderType.MOCK,
            username = credentials.label.ifBlank { "Zeus Sovereign" },
            email = "olympus@zeus.sandbox",
            isPremium = true,
            premiumExpiresEpochMs = System.currentTimeMillis() + 365L * 86_400_000L,
            points = 12_400L,
            storageUsedBytes = 148L * 1024L * 1024L * 1024L,
            storageTotalBytes = 2048L * 1024L * 1024L * 1024L,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        ),
    )

    override suspend fun listTorrents(): Flow<List<Torrent>> = items.asStateFlow()

    override suspend fun addMagnet(magnet: String): Result<Torrent> {
        delay(120)
        val dnMatch = Regex("dn=([^&]+)").find(magnet)?.groupValues?.getOrNull(1)
        val title = dnMatch?.replace('+', ' ') ?: "Olympus Magnet ${items.value.size + 1}"
        val created = Torrent(
            id = "mock_${UUID.randomUUID().toString().take(8)}",
            accountId = "mock_olympus_1",
            providerType = DebridProviderType.MOCK,
            title = title,
            infoHash = magnet.substringAfter("btih:").substringBefore("&").take(40),
            sizeBytes = 2_450_000_000L,
            progress = 1f,
            status = TorrentStatus.CACHED,
            speedBytesPerSec = 0L,
            seeders = 42,
            addedAtEpochMs = System.currentTimeMillis(),
            files = listOf(
                TorrentFile(
                    id = "f1",
                    path = "$title/$title.mp4",
                    name = "$title.mp4",
                    sizeBytes = 2_450_000_000L,
                    mimeType = "video/mp4",
                    isPlayable = true,
                    downloadUrl = SAMPLE_VIDEO_URL,
                ),
            ),
            primaryDownloadLink = SAMPLE_VIDEO_URL,
        )
        items.value = listOf(created) + items.value
        return Result.success(created)
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> {
        delay(120)
        val created = Torrent(
            id = "mock_${UUID.randomUUID().toString().take(8)}",
            accountId = "mock_olympus_1",
            providerType = DebridProviderType.MOCK,
            title = file.nameWithoutExtension,
            infoHash = "deadbeefcafe0000000000000000000000000001",
            sizeBytes = 1_120_000_000L,
            progress = 1f,
            status = TorrentStatus.CACHED,
            addedAtEpochMs = System.currentTimeMillis(),
            files = listOf(
                TorrentFile(
                    id = "f1",
                    path = "${file.nameWithoutExtension}.mp4",
                    name = "${file.nameWithoutExtension}.mp4",
                    sizeBytes = 1_120_000_000L,
                    mimeType = "video/mp4",
                    isPlayable = true,
                    downloadUrl = SAMPLE_VIDEO_URL,
                ),
            ),
            primaryDownloadLink = SAMPLE_VIDEO_URL,
        )
        items.value = listOf(created) + items.value
        return Result.success(created)
    }

    override suspend fun getDownloadLink(id: String): Result<String> = Result.success(SAMPLE_VIDEO_URL)

    override suspend fun unrestrict(url: String): Result<String> = Result.success(
        if (url.startsWith("http")) url else SAMPLE_VIDEO_URL,
    )

    override suspend fun accountInfo(): Result<AccountInfo> = Result.success(
        AccountInfo(
            username = "Zeus Sovereign",
            email = "olympus@zeus.sandbox",
            isPremium = true,
            premiumExpiresEpochMs = System.currentTimeMillis() + 365L * 86_400_000L,
            points = 12_400L,
            storageUsedBytes = 148L * 1024L * 1024L * 1024L,
            storageTotalBytes = 2048L * 1024L * 1024L * 1024L,
        ),
    )

    companion object {
        const val SAMPLE_VIDEO_URL =
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"

        private fun seedTorrents(): List<Torrent> {
            val now = System.currentTimeMillis()
            return listOf(
                Torrent(
                    id = "mock_olympus_doc",
                    accountId = "mock_olympus_1",
                    providerType = DebridProviderType.MOCK,
                    title = "Acropolis.4K.HDR.OpenArchive.mkv",
                    infoHash = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678",
                    sizeBytes = 4_820_000_000L,
                    progress = 1f,
                    status = TorrentStatus.CACHED,
                    speedBytesPerSec = 0L,
                    seeders = 128,
                    addedAtEpochMs = now - 120_000L,
                    files = listOf(
                        TorrentFile(
                            id = "1",
                            path = "Acropolis/Acropolis.4K.HDR.mp4",
                            name = "Acropolis.4K.HDR.mp4",
                            sizeBytes = 4_790_000_000L,
                            mimeType = "video/mp4",
                            isPlayable = true,
                            downloadUrl = SAMPLE_VIDEO_URL,
                        ),
                        TorrentFile(
                            id = "2",
                            path = "Acropolis/Subtitles.en.srt",
                            name = "Subtitles.en.srt",
                            sizeBytes = 128_000L,
                            mimeType = "text/plain",
                            isPlayable = false,
                        ),
                    ),
                    primaryDownloadLink = SAMPLE_VIDEO_URL,
                ),
                Torrent(
                    id = "mock_blender_sintel",
                    accountId = "mock_olympus_1",
                    providerType = DebridProviderType.MOCK,
                    title = "Sintel.Blender.OpenMovie.2160p",
                    infoHash = "9f8e7d6c5b4a392817263544556677889900aabb",
                    sizeBytes = 1_940_000_000L,
                    progress = 0.72f,
                    status = TorrentStatus.CACHING,
                    speedBytesPerSec = 28_500_000L,
                    seeders = 64,
                    addedAtEpochMs = now - 600_000L,
                    files = listOf(
                        TorrentFile(
                            id = "1",
                            path = "Sintel/Sintel.2160p.mp4",
                            name = "Sintel.2160p.mp4",
                            sizeBytes = 1_940_000_000L,
                            mimeType = "video/mp4",
                            isPlayable = true,
                            downloadUrl = SAMPLE_VIDEO_URL,
                        ),
                    ),
                    primaryDownloadLink = SAMPLE_VIDEO_URL,
                ),
            )
        }
    }
}
