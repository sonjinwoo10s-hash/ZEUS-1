package com.zeus.core.network.provider.alldebrid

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
data class AdEnvelope<T>(
    val status: String = "",
    val data: T? = null,
    val error: AdErrorDto? = null,
)

@Serializable
data class AdErrorDto(
    val code: String = "",
    val message: String = "",
)

@Serializable
data class AdUserWrapper(val user: AdUserDto)

@Serializable
data class AdUserDto(
    val username: String = "",
    val email: String = "",
    val isPremium: Boolean = false,
    val premiumUntil: Long = 0L,
    val fidelityPoints: Long = 0L,
)

@Serializable
data class AdMagnetsWrapper(val magnets: List<AdMagnetDto> = emptyList())

@Serializable
data class AdSingleMagnetWrapper(val magnets: AdMagnetDto? = null)

@Serializable
data class AdLinkDto(
    val link: String = "",
    val filename: String = "",
    val size: Long = 0L,
)

@Serializable
data class AdMagnetDto(
    val id: Long = 0L,
    val filename: String = "",
    val size: Long = 0L,
    val hash: String = "",
    val status: String = "",
    val downloaded: Long = 0L,
    val downloadSpeed: Long = 0L,
    val seeders: Int = 0,
    val links: List<AdLinkDto> = emptyList(),
)

@Serializable
data class AdUploadWrapper(val magnets: List<AdUploadedMagnetDto> = emptyList())

@Serializable
data class AdUploadedMagnetDto(
    val id: Long = 0L,
    val name: String = "",
    val hash: String = "",
    val size: Long = 0L,
    val ready: Boolean = false,
)

@Serializable
data class AdUnlockDto(
    val link: String = "",
    val filename: String = "",
    val filesize: Long = 0L,
)

interface AllDebridApi {
    @GET("user")
    suspend fun getUser(
        @Query("agent") agent: String = "zeus",
        @Query("apikey") apiKey: String,
    ): AdEnvelope<AdUserWrapper>

    @GET("magnet/status")
    suspend fun listMagnets(
        @Query("agent") agent: String = "zeus",
        @Query("apikey") apiKey: String,
    ): AdEnvelope<AdMagnetsWrapper>

    @GET("magnet/status")
    suspend fun getMagnetStatus(
        @Query("agent") agent: String = "zeus",
        @Query("apikey") apiKey: String,
        @Query("id") id: String,
    ): AdEnvelope<AdSingleMagnetWrapper>

    @FormUrlEncoded
    @POST("magnet/upload")
    suspend fun uploadMagnet(
        @Query("agent") agent: String = "zeus",
        @Query("apikey") apiKey: String,
        @Field("magnets[]") magnet: String,
    ): AdEnvelope<AdUploadWrapper>

    @Multipart
    @POST("magnet/upload/file")
    suspend fun uploadTorrentFile(
        @Query("agent") agent: String = "zeus",
        @Query("apikey") apiKey: String,
        @Part file: MultipartBody.Part,
    ): AdEnvelope<AdUploadWrapper>

    @GET("link/unlock")
    suspend fun unlockLink(
        @Query("agent") agent: String = "zeus",
        @Query("apikey") apiKey: String,
        @Query("link") link: String,
    ): AdEnvelope<AdUnlockDto>
}

@Singleton
class AllDebridProvider(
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
    ) : this(okHttpClient, json, secretVault, DebridProviderType.ALL_DEBRID.baseUrl)

    private val api: AllDebridApi =
        createRetrofit(baseUrl, okHttpClient, json).create(AllDebridApi::class.java)

    override val providerType: DebridProviderType = DebridProviderType.ALL_DEBRID

    override suspend fun login(credentials: Credentials): Result<Account> = runCatching {
        val resp = api.getUser(apiKey = credentials.apiKey)
        if (resp.status != "success" || resp.data == null) {
            error(resp.error?.message ?: "AllDebrid authentication failed")
        }
        val user = resp.data.user
        val accountId = "ad_${user.username}"
        secretVault.storeSecret(accountId, credentials.apiKey)
        secretVault.setActiveSessionToken(credentials.apiKey)
        Account(
            id = accountId,
            providerType = DebridProviderType.ALL_DEBRID,
            username = credentials.label.ifBlank { user.username },
            email = user.email,
            isPremium = user.isPremium,
            premiumExpiresEpochMs = if (user.premiumUntil > 0L) user.premiumUntil * 1000L else null,
            points = user.fidelityPoints,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun listTorrents(): Flow<List<Torrent>> = flow {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No AllDebrid API key configured" }
        val resp = api.listMagnets(apiKey = token)
        val mapped = resp.data?.magnets.orEmpty().map { dto ->
            val files = dto.links.mapIndexed { idx, l ->
                TorrentFile(
                    id = idx.toString(),
                    path = l.filename,
                    name = l.filename,
                    sizeBytes = l.size,
                    mimeType = guessMimeType(l.filename),
                    isPlayable = isPlayableMediaName(l.filename),
                    downloadUrl = l.link,
                )
            }
            val progress = if (dto.size > 0L) (dto.downloaded.toFloat() / dto.size).coerceIn(0f, 1f) else 0f
            Torrent(
                id = dto.id.toString(),
                accountId = "ad_active",
                providerType = DebridProviderType.ALL_DEBRID,
                title = dto.filename.ifBlank { dto.hash },
                infoHash = dto.hash,
                sizeBytes = dto.size,
                progress = if (mapCommonStatus(dto.status) == TorrentStatus.CACHED) 1f else progress,
                status = mapCommonStatus(dto.status),
                speedBytesPerSec = dto.downloadSpeed,
                seeders = dto.seeders,
                addedAtEpochMs = System.currentTimeMillis(),
                files = files,
                primaryDownloadLink = dto.links.firstOrNull()?.link,
            )
        }
        emit(mapped)
    }

    override suspend fun addMagnet(magnet: String): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No AllDebrid API key configured" }
        val resp = api.uploadMagnet(apiKey = token, magnet = magnet)
        val first = resp.data?.magnets?.firstOrNull()
            ?: error(resp.error?.message ?: "AllDebrid magnet upload failed")
        Torrent(
            id = first.id.toString(),
            accountId = "ad_active",
            providerType = DebridProviderType.ALL_DEBRID,
            title = first.name.ifBlank { first.hash },
            infoHash = first.hash,
            sizeBytes = first.size,
            progress = if (first.ready) 1f else 0f,
            status = if (first.ready) TorrentStatus.CACHED else TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No AllDebrid API key configured" }
        val part = MultipartBody.Part.createFormData(
            "files[]",
            file.name,
            file.asRequestBody("application/x-bittorrent".toMediaType()),
        )
        val resp = api.uploadTorrentFile(apiKey = token, file = part)
        val first = resp.data?.magnets?.firstOrNull()
            ?: error(resp.error?.message ?: "AllDebrid file upload failed")
        Torrent(
            id = first.id.toString(),
            accountId = "ad_active",
            providerType = DebridProviderType.ALL_DEBRID,
            title = first.name.ifBlank { file.nameWithoutExtension },
            infoHash = first.hash,
            sizeBytes = first.size,
            progress = if (first.ready) 1f else 0f,
            status = if (first.ready) TorrentStatus.CACHED else TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun getDownloadLink(id: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No AllDebrid API key configured" }
        val resp = api.getMagnetStatus(apiKey = token, id = id)
        val raw = resp.data?.magnets?.links?.firstOrNull()?.link
            ?: error(resp.error?.message ?: "No ready link on AllDebrid")
        api.unlockLink(apiKey = token, link = raw).data?.link
            ?: error("AllDebrid unlock failed")
    }

    override suspend fun unrestrict(url: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No AllDebrid API key configured" }
        val resp = api.unlockLink(apiKey = token, link = url)
        resp.data?.link ?: error(resp.error?.message ?: "AllDebrid unlock failed")
    }

    override suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No AllDebrid API key configured" }
        val resp = api.getUser(apiKey = token)
        val user = resp.data?.user ?: error(resp.error?.message ?: "AllDebrid account error")
        AccountInfo(
            username = user.username,
            email = user.email,
            isPremium = user.isPremium,
            premiumExpiresEpochMs = if (user.premiumUntil > 0L) user.premiumUntil * 1000L else null,
            points = user.fidelityPoints,
            storageUsedBytes = 0L,
            storageTotalBytes = 0L,
        )
    }
}
