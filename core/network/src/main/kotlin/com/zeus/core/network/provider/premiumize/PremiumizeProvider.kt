package com.zeus.core.network.provider.premiumize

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
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

@Serializable
data class PmAccountInfoDto(
    val status: String = "",
    val message: String? = null,
    @SerialName("customer_id") val customerId: String = "",
    @SerialName("premium_until") val premiumUntil: Long = 0L,
    @SerialName("limit_used") val limitUsed: Double = 0.0,
    @SerialName("space_used") val spaceUsed: Long = 0L,
)

@Serializable
data class PmTransferDto(
    val id: String = "",
    val name: String = "",
    val message: String? = null,
    val status: String = "",
    val progress: Float = 0f,
    @SerialName("folder_id") val folderId: String? = null,
    @SerialName("file_id") val fileId: String? = null,
)

@Serializable
data class PmTransferListDto(
    val status: String = "",
    val transfers: List<PmTransferDto> = emptyList(),
)

@Serializable
data class PmCreateTransferDto(
    val status: String = "",
    val id: String = "",
    val name: String = "",
    val message: String? = null,
)

@Serializable
data class PmDirectDlContentDto(
    val path: String = "",
    val size: Long = 0L,
    val link: String = "",
)

@Serializable
data class PmDirectDlDto(
    val status: String = "",
    val message: String? = null,
    val location: String? = null,
    val content: List<PmDirectDlContentDto> = emptyList(),
)

interface PremiumizeApi {
    @GET("account/info")
    suspend fun getAccountInfo(@Query("apikey") apiKey: String): PmAccountInfoDto

    @GET("transfer/list")
    suspend fun listTransfers(@Query("apikey") apiKey: String): PmTransferListDto

    @FormUrlEncoded
    @POST("transfer/create")
    suspend fun createTransfer(
        @Query("apikey") apiKey: String,
        @Field("src") src: String,
    ): PmCreateTransferDto

    @Multipart
    @POST("transfer/create")
    suspend fun createTransferFile(
        @Query("apikey") apiKey: String,
        @Part file: MultipartBody.Part,
    ): PmCreateTransferDto

    @FormUrlEncoded
    @POST("transfer/directdl")
    suspend fun directDl(
        @Query("apikey") apiKey: String,
        @Field("src") src: String,
    ): PmDirectDlDto
}

@Singleton
class PremiumizeProvider(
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
    ) : this(okHttpClient, json, secretVault, DebridProviderType.PREMIUMIZE.baseUrl)

    private val api: PremiumizeApi =
        createRetrofit(baseUrl, okHttpClient, json).create(PremiumizeApi::class.java)

    override val providerType: DebridProviderType = DebridProviderType.PREMIUMIZE

    override suspend fun login(credentials: Credentials): Result<Account> = runCatching {
        val info = api.getAccountInfo(credentials.apiKey)
        if (info.status != "success") {
            error(info.message ?: "Premiumize authentication failed")
        }
        val accountId = "pm_${info.customerId.ifBlank { "user" }}"
        secretVault.storeSecret(accountId, credentials.apiKey)
        secretVault.setActiveSessionToken(credentials.apiKey)
        Account(
            id = accountId,
            providerType = DebridProviderType.PREMIUMIZE,
            username = credentials.label.ifBlank { "Premiumize #${info.customerId}" },
            isPremium = info.premiumUntil > (System.currentTimeMillis() / 1000L),
            premiumExpiresEpochMs = if (info.premiumUntil > 0L) info.premiumUntil * 1000L else null,
            storageUsedBytes = info.spaceUsed,
            storageTotalBytes = 1_000_000_000_000L,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun listTorrents(): Flow<List<Torrent>> = flow {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Premiumize API key configured" }
        val list = api.listTransfers(token).transfers.map { dto ->
            val files = listOf(
                TorrentFile(
                    id = dto.fileId ?: dto.id,
                    path = dto.name,
                    name = dto.name,
                    sizeBytes = 0L,
                    mimeType = guessMimeType(dto.name),
                    isPlayable = isPlayableMediaName(dto.name),
                ),
            )
            Torrent(
                id = dto.id,
                accountId = "pm_active",
                providerType = DebridProviderType.PREMIUMIZE,
                title = dto.name,
                progress = dto.progress.coerceIn(0f, 1f),
                status = mapCommonStatus(dto.status),
                addedAtEpochMs = System.currentTimeMillis(),
                files = files,
            )
        }
        emit(list)
    }

    override suspend fun addMagnet(magnet: String): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Premiumize API key configured" }
        val resp = api.createTransfer(token, magnet)
        if (resp.status != "success") {
            error(resp.message ?: "Premiumize transfer creation failed")
        }
        Torrent(
            id = resp.id,
            accountId = "pm_active",
            providerType = DebridProviderType.PREMIUMIZE,
            title = resp.name.ifBlank { "Premiumize Transfer" },
            status = TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Premiumize API key configured" }
        val part = MultipartBody.Part.createFormData(
            "file",
            file.name,
            file.asRequestBody("application/x-bittorrent".toMediaType()),
        )
        val resp = api.createTransferFile(token, part)
        if (resp.status != "success") {
            error(resp.message ?: "Premiumize file upload failed")
        }
        Torrent(
            id = resp.id,
            accountId = "pm_active",
            providerType = DebridProviderType.PREMIUMIZE,
            title = resp.name.ifBlank { file.nameWithoutExtension },
            status = TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun getDownloadLink(id: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Premiumize API key configured" }
        val resp = api.directDl(token, id)
        resp.content.firstOrNull()?.link
            ?: resp.location
            ?: error(resp.message ?: "No Premiumize download link")
    }

    override suspend fun unrestrict(url: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Premiumize API key configured" }
        val resp = api.directDl(token, url)
        resp.content.firstOrNull()?.link
            ?: resp.location
            ?: error(resp.message ?: "Premiumize unrestrict failed")
    }

    override suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Premiumize API key configured" }
        val info = api.getAccountInfo(token)
        AccountInfo(
            username = "Premiumize #${info.customerId}",
            email = "",
            isPremium = info.premiumUntil > (System.currentTimeMillis() / 1000L),
            premiumExpiresEpochMs = if (info.premiumUntil > 0L) info.premiumUntil * 1000L else null,
            points = (info.limitUsed * 100).toLong(),
            storageUsedBytes = info.spaceUsed,
            storageTotalBytes = 1_000_000_000_000L,
        )
    }
}
