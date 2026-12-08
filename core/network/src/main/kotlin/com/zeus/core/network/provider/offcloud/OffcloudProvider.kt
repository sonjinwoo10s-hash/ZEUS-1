package com.zeus.core.network.provider.offcloud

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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

@Serializable
data class OcAccountInfoDto(
    val email: String = "",
    val userId: String = "",
    val isPremium: Boolean = false,
    val expirationDate: String? = null,
    val error: String? = null,
)

@Serializable
data class OcHistoryItemDto(
    val requestId: String = "",
    val fileName: String = "",
    val fileSize: Long = 0L,
    val status: String = "",
    val server: String = "",
    val url: String = "",
    val originalLink: String = "",
)

@Serializable
data class OcCloudResponseDto(
    val requestId: String = "",
    val fileName: String = "",
    val status: String = "",
    val url: String = "",
    val error: String? = null,
)

interface OffcloudApi {
    @GET("account/info")
    suspend fun getAccountInfo(@Query("key") apiKey: String): OcAccountInfoDto

    @GET("cloud/history")
    suspend fun getCloudHistory(@Query("key") apiKey: String): List<OcHistoryItemDto>

    @FormUrlEncoded
    @POST("cloud")
    suspend fun addCloud(
        @Query("key") apiKey: String,
        @Field("url") url: String,
    ): OcCloudResponseDto

    @Multipart
    @POST("cloud")
    suspend fun addCloudFile(
        @Query("key") apiKey: String,
        @Part file: MultipartBody.Part,
    ): OcCloudResponseDto

    @FormUrlEncoded
    @POST("download")
    suspend fun unrestrictUrl(
        @Query("key") apiKey: String,
        @Field("url") url: String,
    ): OcCloudResponseDto
}

@Singleton
class OffcloudProvider(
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
    ) : this(okHttpClient, json, secretVault, DebridProviderType.OFFCLOUD.baseUrl)

    private val api: OffcloudApi =
        createRetrofit(baseUrl, okHttpClient, json).create(OffcloudApi::class.java)

    override val providerType: DebridProviderType = DebridProviderType.OFFCLOUD

    override suspend fun login(credentials: Credentials): Result<Account> = runCatching {
        val info = api.getAccountInfo(credentials.apiKey)
        if (!info.error.isNullOrBlank()) {
            error(info.error)
        }
        val accountId = "oc_${info.userId.ifBlank { info.email.ifBlank { "user" } }}"
        secretVault.storeSecret(accountId, credentials.apiKey)
        secretVault.setActiveSessionToken(credentials.apiKey)
        Account(
            id = accountId,
            providerType = DebridProviderType.OFFCLOUD,
            username = credentials.label.ifBlank { info.email.substringBefore("@").ifBlank { "Offcloud" } },
            email = info.email,
            isPremium = info.isPremium,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun listTorrents(): Flow<List<Torrent>> = flow {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Offcloud API key configured" }
        val items = api.getCloudHistory(token).map { dto ->
            val files = listOf(
                TorrentFile(
                    id = dto.requestId,
                    path = dto.fileName,
                    name = dto.fileName,
                    sizeBytes = dto.fileSize,
                    mimeType = guessMimeType(dto.fileName),
                    isPlayable = isPlayableMediaName(dto.fileName),
                    downloadUrl = dto.url.ifBlank { null },
                ),
            )
            val status = mapCommonStatus(dto.status)
            Torrent(
                id = dto.requestId,
                accountId = "oc_active",
                providerType = DebridProviderType.OFFCLOUD,
                title = dto.fileName.ifBlank { dto.originalLink },
                sizeBytes = dto.fileSize,
                progress = if (status == TorrentStatus.CACHED) 1f else 0.3f,
                status = status,
                addedAtEpochMs = System.currentTimeMillis(),
                files = files,
                primaryDownloadLink = dto.url.ifBlank { null },
            )
        }
        emit(items)
    }

    override suspend fun addMagnet(magnet: String): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Offcloud API key configured" }
        val resp = api.addCloud(token, magnet)
        if (!resp.error.isNullOrBlank()) error(resp.error)
        Torrent(
            id = resp.requestId,
            accountId = "oc_active",
            providerType = DebridProviderType.OFFCLOUD,
            title = resp.fileName.ifBlank { "Offcloud Cloud Transfer" },
            status = mapCommonStatus(resp.status),
            addedAtEpochMs = System.currentTimeMillis(),
            primaryDownloadLink = resp.url.ifBlank { null },
        )
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Offcloud API key configured" }
        val part = MultipartBody.Part.createFormData(
            "file",
            file.name,
            file.asRequestBody("application/x-bittorrent".toMediaType()),
        )
        val resp = api.addCloudFile(token, part)
        if (!resp.error.isNullOrBlank()) error(resp.error)
        Torrent(
            id = resp.requestId,
            accountId = "oc_active",
            providerType = DebridProviderType.OFFCLOUD,
            title = resp.fileName.ifBlank { file.nameWithoutExtension },
            status = mapCommonStatus(resp.status),
            addedAtEpochMs = System.currentTimeMillis(),
            primaryDownloadLink = resp.url.ifBlank { null },
        )
    }

    override suspend fun getDownloadLink(id: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Offcloud API key configured" }
        val item = api.getCloudHistory(token).firstOrNull { it.requestId == id }
        item?.url?.takeIf { it.isNotBlank() } ?: error("No Offcloud download link for $id")
    }

    override suspend fun unrestrict(url: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Offcloud API key configured" }
        val resp = api.unrestrictUrl(token, url)
        resp.url.takeIf { it.isNotBlank() } ?: error(resp.error ?: "Offcloud unrestrict failed")
    }

    override suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Offcloud API key configured" }
        val info = api.getAccountInfo(token)
        AccountInfo(
            username = info.email.substringBefore("@").ifBlank { "Offcloud" },
            email = info.email,
            isPremium = info.isPremium,
            premiumExpiresEpochMs = null,
            points = 0L,
            storageUsedBytes = 0L,
            storageTotalBytes = 0L,
        )
    }
}
