package com.zeus.core.network.provider.realdebrid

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
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable
data class RdUserDto(
    val id: Long = 0L,
    val username: String = "",
    val email: String = "",
    val points: Long = 0L,
    val type: String = "free",
    val premium: Long = 0L,
)

@Serializable
data class RdTorrentDto(
    val id: String = "",
    val filename: String = "",
    val hash: String = "",
    val bytes: Long = 0L,
    val progress: Float = 0f,
    val status: String = "",
    val speed: Long = 0L,
    val seeders: Int = 0,
    val links: List<String> = emptyList(),
)

@Serializable
data class RdTorrentInfoFileDto(
    val id: Int = 0,
    val path: String = "",
    val bytes: Long = 0L,
    val selected: Int = 1,
)

@Serializable
data class RdTorrentInfoDto(
    val id: String = "",
    val filename: String = "",
    val hash: String = "",
    val bytes: Long = 0L,
    val progress: Float = 0f,
    val status: String = "",
    val links: List<String> = emptyList(),
    val files: List<RdTorrentInfoFileDto> = emptyList(),
)

@Serializable
data class RdAddTorrentResponse(
    val id: String = "",
    val uri: String = "",
)

@Serializable
data class RdUnrestrictDto(
    val id: String = "",
    val filename: String = "",
    val download: String = "",
    val filesize: Long = 0L,
)

interface RealDebridApi {
    @GET("user")
    suspend fun getUser(@Header("Authorization") auth: String): RdUserDto

    @GET("torrents")
    suspend fun getTorrents(@Header("Authorization") auth: String): List<RdTorrentDto>

    @GET("torrents/info/{id}")
    suspend fun getTorrentInfo(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
    ): RdTorrentInfoDto

    @FormUrlEncoded
    @POST("torrents/addMagnet")
    suspend fun addMagnet(
        @Header("Authorization") auth: String,
        @Field("magnet") magnet: String,
    ): RdAddTorrentResponse

    @PUT("torrents/addTorrent")
    suspend fun addTorrent(
        @Header("Authorization") auth: String,
        @Body body: RequestBody,
    ): RdAddTorrentResponse

    @FormUrlEncoded
    @POST("torrents/selectFiles/{id}")
    suspend fun selectFiles(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Field("files") files: String = "all",
    )

    @FormUrlEncoded
    @POST("unrestrict/link")
    suspend fun unrestrictLink(
        @Header("Authorization") auth: String,
        @Field("link") link: String,
    ): RdUnrestrictDto
}

@Singleton
class RealDebridProvider(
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
    ) : this(okHttpClient, json, secretVault, DebridProviderType.REAL_DEBRID.baseUrl)

    private val api: RealDebridApi =
        createRetrofit(baseUrl, okHttpClient, json).create(RealDebridApi::class.java)

    override val providerType: DebridProviderType = DebridProviderType.REAL_DEBRID

    private fun authHeader(token: String) = "Bearer $token"

    override suspend fun login(credentials: Credentials): Result<Account> = runCatching {
        val user = api.getUser(authHeader(credentials.apiKey))
        val accountId = "rd_${user.id}"
        secretVault.storeSecret(accountId, credentials.apiKey)
        secretVault.setActiveSessionToken(credentials.apiKey)
        Account(
            id = accountId,
            providerType = DebridProviderType.REAL_DEBRID,
            username = credentials.label.ifBlank { user.username },
            email = user.email,
            isPremium = user.type.equals("premium", ignoreCase = true) || user.premium > 0L,
            premiumExpiresEpochMs = if (user.premium > 0L) {
                System.currentTimeMillis() + user.premium * 1000L
            } else {
                null
            },
            points = user.points,
            isActive = true,
            lastSyncedEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun listTorrents(): Flow<List<Torrent>> = flow {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Real-Debrid API key configured" }
        val list = api.getTorrents(authHeader(token)).map { dto ->
            val files = dto.links.mapIndexed { idx, link ->
                val name = dto.filename.ifBlank { "File ${idx + 1}" }
                TorrentFile(
                    id = idx.toString(),
                    path = name,
                    name = name,
                    sizeBytes = dto.bytes,
                    mimeType = guessMimeType(name),
                    isPlayable = isPlayableMediaName(name),
                    downloadUrl = link,
                )
            }
            Torrent(
                id = dto.id,
                accountId = "rd_active",
                providerType = DebridProviderType.REAL_DEBRID,
                title = dto.filename.ifBlank { dto.hash },
                infoHash = dto.hash,
                sizeBytes = dto.bytes,
                progress = (dto.progress / 100f).coerceIn(0f, 1f),
                status = mapCommonStatus(dto.status),
                speedBytesPerSec = dto.speed,
                seeders = dto.seeders,
                addedAtEpochMs = System.currentTimeMillis(),
                files = files,
                primaryDownloadLink = dto.links.firstOrNull(),
            )
        }
        emit(list)
    }

    override suspend fun addMagnet(magnet: String): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Real-Debrid API key configured" }
        val added = api.addMagnet(authHeader(token), magnet)
        runCatching { api.selectFiles(authHeader(token), added.id, "all") }
        Torrent(
            id = added.id,
            accountId = "rd_active",
            providerType = DebridProviderType.REAL_DEBRID,
            title = "Real-Debrid Transfer ${added.id}",
            status = TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun addTorrentFile(file: File): Result<Torrent> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Real-Debrid API key configured" }
        val body = file.asRequestBody("application/x-bittorrent".toMediaType())
        val added = api.addTorrent(authHeader(token), body)
        runCatching { api.selectFiles(authHeader(token), added.id, "all") }
        Torrent(
            id = added.id,
            accountId = "rd_active",
            providerType = DebridProviderType.REAL_DEBRID,
            title = file.nameWithoutExtension,
            status = TorrentStatus.CACHING,
            addedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun getDownloadLink(id: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Real-Debrid API key configured" }
        val info = api.getTorrentInfo(authHeader(token), id)
        val rawLink = info.links.firstOrNull() ?: error("No ready links for torrent $id")
        api.unrestrictLink(authHeader(token), rawLink).download
    }

    override suspend fun unrestrict(url: String): Result<String> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Real-Debrid API key configured" }
        api.unrestrictLink(authHeader(token), url).download
    }

    override suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val token = secretVault.currentSessionToken()
        require(token.isNotBlank()) { "No Real-Debrid API key configured" }
        val user = api.getUser(authHeader(token))
        AccountInfo(
            username = user.username,
            email = user.email,
            isPremium = user.type.equals("premium", ignoreCase = true) || user.premium > 0L,
            premiumExpiresEpochMs = if (user.premium > 0L) {
                System.currentTimeMillis() + user.premium * 1000L
            } else {
                null
            },
            points = user.points,
            storageUsedBytes = 0L,
            storageTotalBytes = 0L,
        )
    }
}
