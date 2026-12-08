package com.zeus.core.network.provider.debridlink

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
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

@Serializable
data class DlEnvelope<T>(
    val success: Boolean = false,
    val error: String? = null,
    val value: T? = null,
)

@Serializable
data class DlAccountDto(
    val username: String = "",
    val email: String = "",
    val accountType: Int = 0,
    val premiumLeft: Long = 0L,
    val pts: Long = 0L,
)

@Serializable
data class DlSeedboxFileDto(
    val id: String = "",
    val name: String = "",
    val size: Long = 0L,
    val downloadUrl: String = "",
)

@Serializable
data class DlSeedboxTorrentDto(
    val id: String = "",
    val name: String = "",
    val hashString: String = "",
    val totalSize: Long = 0L,
    val downloadPercent: Float = 0f,
    val downloadSpeed: Long = 0L,
    val peersConnected: Int = 0,
    val files: List<DlSeedboxFileDto> = emptyList(),
)

@Serializable
data class DlDownloaderDto(
    val id: String = "",
    val name: String = "",
    val downloadUrl: String = "",
)

interface DebridLinkApi {
    @GET("account/infos")
    suspend fun getAccountInfos(@Header("Authorization") auth: String): DlEnvelope<DlAccountDto>

    @GET("seedbox/list")
    suspend fun listSeedbox(
        @Header("Authorization") auth: String,
        @Query("ids") ids: String? = null,
    ): DlEnvelope<List<DlSeedboxTorrentDto>>

    @FormUrlEncoded
    @POST("seedbox/add")
    suspend fun addSeedboxUrl(
        @Header("Authorization") auth: String,
        @Field("url") url: String,
        @Field("async") async: Boolean = true,
    ): DlEnvelope<DlSeedboxTorrentDto>

    @Multipart
    @POST("seedbox/add")
    suspend fun addSeedboxFile(
        @Header("Authorization") auth: String,
        @Part file: MultipartBody.Part,
    ): DlEnvelope<DlSeedboxTorrentDto>

    @FormUrlEncoded
    @POST("downloader/add")
    suspend fun unrestrict(
        @Header("Authorization") auth: String,
        @Field("url") url: String,
    ): DlEnvelope<DlDownloaderDto>
}

@Singleton
class DebridLinkProvider(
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
    ) : this(okHttpClient, json, secretVault, DebridProviderType.DEBRID_LINK.baseUrl)

    private val api: DebridLinkApi =
        createRetrofit(baseUrl, okHttpClient, json).create(DebridLinkApi::class.java)

    override val providerType: DebridProviderType = DebridProviderType.DEBRID_LINK

    private fun authHeader(token: String) = "Bearer $token"

    override suspend fun login(credentials: Credentials): Result<Account> = runCatching {
        val resp = api.getAccountInfos(authHeader(credentials.apiKey))
        val user = resp.value ?: error(resp.error ?: "Debrid-Link authentication failed")
        val accountId = "dl_${user.username}"
        secretVault.storeSecret(accountId, credentials.apiKey)
        secretVault.setActiveSessionToken(credentials.apiKey)
        Account(
            id = accountId,
            providerType = DebridProviderType.DEBRID_LINK,
            username = credentials.label.ifBlank { user.username },
            email = user.email,
            isPremium = user.accountType > 0 || user.premiumLeft > 0L,
            premiumExpiresEpochMs = if (user.premiumLeft > 0L) {
                System.currentTimeMillis() + user.premiumLeft * 1000L
            } else {
                null
            },
            points = user.pts,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun listTorrents(): Flow<List<Torrent>> = flow {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Debrid-Link API key configured" }
        val resp = api.listSeedbox(authHeader(token))
        val mapped = resp.value.orEmpty().map { dto ->
            val files = dto.files.map { f ->
                TorrentFile(
                    id = f.id,
                    path = f.name,
                    name = f.name,
                    sizeBytes = f.size,
                    mimeType = guessMimeType(f.name),
                    isPlayable = isPlayableMediaName(f.name),
                    downloadUrl = f.downloadUrl,
                )
            }
            val pct = (dto.downloadPercent / 100f).coerceIn(0f, 1f)
            Torrent(
                id = dto.id,
                accountId = "dl_active",
                providerType = DebridProviderType.DEBRID_LINK,
                title = dto.name.ifBlank { dto.hashString },
                infoHash = dto.hashString,
                sizeBytes = dto.totalSize,
                progress = pct,
                status = if (pct >= 1f) TorrentStatus.CACHED else TorrentStatus.DOWNLOADING,
                speedBytesPerSec = dto.downloadSpeed,
                seeders = dto.peersConnected,
                addedAtEpochMs = System.currentTimeMillis(),
                files = files,
                primaryDownloadLink = files.firstOrNull()?.downloadUrl,
            )
        }
        emit(mapped)
    }

    override suspend fun addMagnet(magnet: String): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Debrid-Link API key configured" }
        val resp = api.addSeedboxUrl(authHeader(token), magnet)
        val dto = resp.value ?: error(resp.error ?: "Debrid-Link add magnet failed")
        Torrent(
            id = dto.id,
            accountId = "dl_active",
            providerType = DebridProviderType.DEBRID_LINK,
            title = dto.name.ifBlank { dto.hashString },
            infoHash = dto.hashString,
            sizeBytes = dto.totalSize,
            status = TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Debrid-Link API key configured" }
        val part = MultipartBody.Part.createFormData(
            "file",
            file.name,
            file.asRequestBody("application/x-bittorrent".toMediaType()),
        )
        val resp = api.addSeedboxFile(authHeader(token), part)
        val dto = resp.value ?: error(resp.error ?: "Debrid-Link upload failed")
        Torrent(
            id = dto.id,
            accountId = "dl_active",
            providerType = DebridProviderType.DEBRID_LINK,
            title = dto.name.ifBlank { file.nameWithoutExtension },
            infoHash = dto.hashString,
            sizeBytes = dto.totalSize,
            status = TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun getDownloadLink(id: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Debrid-Link API key configured" }
        val resp = api.listSeedbox(authHeader(token), ids = id)
        resp.value?.firstOrNull()?.files?.firstOrNull()?.downloadUrl
            ?: error(resp.error ?: "No download link ready on Debrid-Link")
    }

    override suspend fun unrestrict(url: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Debrid-Link API key configured" }
        val resp = api.unrestrict(authHeader(token), url)
        resp.value?.downloadUrl ?: error(resp.error ?: "Debrid-Link unrestrict failed")
    }

    override suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Debrid-Link API key configured" }
        val resp = api.getAccountInfos(authHeader(token))
        val user = resp.value ?: error(resp.error ?: "Debrid-Link account error")
        AccountInfo(
            username = user.username,
            email = user.email,
            isPremium = user.accountType > 0 || user.premiumLeft > 0L,
            premiumExpiresEpochMs = if (user.premiumLeft > 0L) {
                System.currentTimeMillis() + user.premiumLeft * 1000L
            } else {
                null
            },
            points = user.pts,
            storageUsedBytes = 0L,
            storageTotalBytes = 0L,
        )
    }
}
