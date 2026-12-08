package com.zeus.core.domain.provider

import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.AccountInfo
import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.Torrent
import java.io.File
import kotlinx.coroutines.flow.Flow

interface DebridProvider {
    val providerType: DebridProviderType

    suspend fun login(credentials: Credentials): Result<Account>

    suspend fun listTorrents(): Flow<List<Torrent>>

    suspend fun addMagnet(magnet: String): Result<Torrent>

    suspend fun addTorrentFile(file: File): Result<Torrent>

    suspend fun getDownloadLink(id: String): Result<String>

    suspend fun unrestrict(url: String): Result<String>

    suspend fun accountInfo(): Result<AccountInfo>
}
