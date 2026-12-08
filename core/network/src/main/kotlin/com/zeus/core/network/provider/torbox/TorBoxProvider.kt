package com.zeus.core.network.provider.torbox

import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.AccountInfo
import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentFile
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.provider.DebridProvider
import com.zeus.core.network.provider.createRetrofit
import com.zeus.core.network.provider.guessMimeType
import com.zeus.core.network.provider.isPlayableMediaName
import com.zeus.core.network.provider.mapCommonStatus
import com.zeus.core.network.security.KeystoreSecretVault
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

@Serializable
data class TorBoxEnvelope<T>(
    val success: Boolean = false,
    val detail: String? = null,
    val data: T? = null,
)

@Serializable
data class TorBoxUserDto(
    val id: Long = 0L,
    val email: String = "",
    val plan: Int = 0,
    @SerialName("total_downloaded") val totalDownloaded: Long = 0L,
    @SerialName("premium_expires_at") val premiumExpiresAt: String? = null,
)

@Serializable
data class TorBoxFileDto(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("short_name") val shortName: String = "",
    val size: Long = 0L,
)

@Serializable
data class TorBoxTorrentDto(
    val id: Long = 0L,
    val name: String = "",
    val hash: String = "",
    val size: Long = 0L,
    val progress: Float = 0f,
    @SerialName("download_state") val downloadState: String = "",
    @SerialName("download_speed") val downloadSpeed: Long = 0L,
    val seeds: Int = 0,
    @SerialName("download_present") val downloadPresent: Boolean = false,
    val files: List<TorBoxFileDto> = emptyList(),
)

@Serializable
data class TorBoxCreateTorrentDto(
    @SerialName("torrent_id") val torrentId: Long = 0L,
    val hash: String = "",
)

@Serializable
data class TorBoxWebDlDto(
    @SerialName("webdownload_id") val webDownloadId: Long = 0L,
)

interface TorBoxApi {
    @GET("v1/api/user/me")
    suspend fun getUserMe(
        @Header("Authorization") auth: String,
    ): TorBoxEnvelope<TorBoxUserDto>

    @GET("v1/api/torrents/mylist")
    suspend fun listTorrents(
        @Header("Authorization") auth: String,
    ): TorBoxEnvelope<List<TorBoxTorrentDto>>

    @FormUrlEncoded
    @POST("v1/api/torrents/createtorrent")
    suspend fun createMagnet(
        @Header("Authorization") auth: String,
        @Field("magnet") magnet: String,
    ): TorBoxEnvelope<TorBoxCreateTorrentDto>

    @Multipart
    @POST("v1/api/torrents/createtorrent")
    suspend fun uploadTorrentFile(
        @Header("Authorization") auth: String,
        @Part file: MultipartBody.Part,
    ): TorBoxEnvelope<TorBoxCreateTorrentDto>

    @GET("v1/api/torrents/requestdl")
    suspend fun requestDownloadLink(
        @Header("Authorization") auth: String,
        @Query("token") token: String,
        @Query("torrent_id") torrentId: String,
        @Query("file_id") fileId: String? = null,
        @Query("zip_link") zipLink: Boolean = false,
    ): TorBoxEnvelope<String>

    @FormUrlEncoded
    @POST("v1/api/webdl/createwebdownload")
    suspend fun createWebDownload(
        @Header("Authorization") auth: String,
        @Field("link") link: String,
    ): TorBoxEnvelope<TorBoxWebDlDto>

    @GET("v1/api/webdl/requestdl")
    suspend fun requestWebDownloadLink(
        @Header("Authorization") auth: String,
        @Query("token") token: String,
        @Query("web_id") webId: Long,
    ): TorBoxEnvelope<String>
}

@Singleton
class TorBoxProvider(
    okHttpClient: OkHttpClient,
    json: Json,
    private val secretVault: KeystoreSecretVault,
    baseUrl: String,
) : DebridProvider {

    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json,
        secretVault: KeystoreSecretVault,
    ) : this(okHttpClient, json, secretVault, DebridProviderType.TORBOX.baseUrl)

    private val api: TorBoxApi = createRetrofit(baseUrl, okHttpClient, json).create(TorBoxApi::class.java)

    override val providerType: DebridProviderType = DebridProviderType.TORBOX

    private fun authHeader(token: String) = "Bearer $token"

    override suspend fun login(credentials: Credentials): Result<Account> = runCatching {
        val resp = api.getUserMe(authHeader(credentials.apiKey))
        if (!resp.success || resp.data == null) {
            error(resp.detail ?: "TorBox authentication failed")
        }
        val user = resp.data
        val accountId = "torbox_${user.id}"
        secretVault.storeSecret(accountId, credentials.apiKey)
        secretVault.setActiveSessionToken(credentials.apiKey)
        Account(
            id = accountId,
            providerType = DebridProviderType.TORBOX,
            username = credentials.label.ifBlank { user.email.substringBefore("@").ifBlank { "TorBox User" } },
            email = user.email,
            isPremium = user.plan > 0,
            storageUsedBytes = user.totalDownloaded,
            storageTotalBytes = 0L,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun listTorrents(): Flow<List<Torrent>> = flow {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No TorBox API key configured" }
        val resp = api.listTorrents(authHeader(token))
        val mapped = resp.data.orEmpty().map { dto ->
            val files = dto.files.map { f ->
                val display = f.shortName.ifBlank { f.name }
                TorrentFile(
                    id = f.id.toString(),
                    path = f.name,
                    name = display,
                    sizeBytes = f.size,
                    mimeType = guessMimeType(display),
                    isPlayable = isPlayableMediaName(display),
                )
            }
            Torrent(
                id = dto.id.toString(),
                accountId = "torbox_active",
                providerType = DebridProviderType.TORBOX,
                title = dto.name.ifBlank { dto.hash },
                infoHash = dto.hash,
                sizeBytes = dto.size,
                progress = dto.progress.coerceIn(0f, 1f),
                status = if (dto.downloadPresent) TorrentStatus.CACHED else mapCommonStatus(dto.downloadState),
                speedBytesPerSec = dto.downloadSpeed,
                seeders = dto.seeds,
                addedAtEpochMs = System.currentTimeMillis(),
                files = files,
            )
        }
        emit(mapped)
    }

    override suspend fun addMagnet(magnet: String): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No TorBox API key configured" }
        val resp = api.createMagnet(authHeader(token), magnet)
        if (!resp.success || resp.data == null) {
            error(resp.detail ?: "Failed to add magnet on TorBox")
        }
        Torrent(
            id = resp.data.torrentId.toString(),
            accountId = "torbox_active",
            providerType = DebridProviderType.TORBOX,
            title = resp.data.hash.ifBlank { "TorBox Transfer" },
            infoHash = resp.data.hash,
            status = TorrentStatus.QUEUED,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No TorBox API key configured" }
        val part = MultipartBody.Part.createFormData(
            "file",
            file.name,
            file.asRequestBody("application/x-bittorrent".toMediaType()),
        )
        val resp = api.uploadTorrentFile(authHeader(token), part)
        if (!resp.success || resp.data == null) {
            error(resp.detail ?: "Failed to upload torrent to TorBox")
        }
        Torrent(
            id = resp.data.torrentId.toString(),
            accountId = "torbox_active",
            providerType = DebridProviderType.TORBOX,
            title = file.nameWithoutExtension,
            infoHash = resp.data.hash,
            status = TorrentStatus.QUEUED,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun getDownloadLink(id: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No TorBox API key configured" }
        val parts = id.split(":", limit = 2)
        val torrentId = parts[0]
        val fileId = parts.getOrNull(1)
        val resp = api.requestDownloadLink(
            auth = authHeader(token),
            token = token,
            torrentId = torrentId,
            fileId = fileId,
            zipLink = fileId == null,
        )
        if (!resp.success || resp.data.isNullOrBlank()) {
            error(resp.detail ?: "Unable to resolve TorBox download link")
        }
        resp.data
    }

    override suspend fun unrestrict(url: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No TorBox API key configured" }
        val created = api.createWebDownload(authHeader(token), url)
        val webId = created.data?.webDownloadId ?: error(created.detail ?: "Web download failed")
        val dl = api.requestWebDownloadLink(authHeader(token), token, webId)
        dl.data ?: error(dl.detail ?: "Unable to unrestrict link on TorBox")
    }

    override suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No TorBox API key configured" }
        val resp = api.getUserMe(authHeader(token))
        val user = resp.data ?: error(resp.detail ?: "Unable to fetch TorBox account")
        AccountInfo(
            username = user.email.substringBefore("@").ifBlank { "TorBox" },
            email = user.email,
            isPremium = user.plan > 0,
            premiumExpiresEpochMs = null,
            points = 0L,
            storageUsedBytes = user.totalDownloaded,
            storageTotalBytes = 0L,
        )
    }
}
