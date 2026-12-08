package com.zeus.core.network.config

import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.network.interceptor.SecretLogRedactor
import com.zeus.core.network.interceptor.ZeusUserAgentInterceptor
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request

/**
 * Single shared OkHttp configuration across the entire ZEUS app.
 * Provides HTTP/2 multiplexing, pooled keep-alive sockets, and DNS/TLS connection warmup
 * for the top 3 Debrid hosts on startup and network transitions.
 */
@Singleton
class ZeusOkHttpConfig @Inject constructor() {

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val connectionPool: ConnectionPool = ConnectionPool(
        maxIdleConnections = 24,
        keepAliveDuration = 5,
        timeUnit = TimeUnit.MINUTES,
    )

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(ZeusUserAgentInterceptor())
        .addInterceptor(SecretLogRedactor.createLoggingInterceptor(isDebug = true))
        .build()

    fun warmUpDebridHosts() {
        val topHosts = listOf(
            DebridProviderType.TORBOX.baseUrl,
            DebridProviderType.REAL_DEBRID.baseUrl,
            DebridProviderType.ALL_DEBRID.baseUrl,
        )
        warmupScope.launch {
            topHosts.forEach { baseUrl ->
                launch {
                    runCatching {
                        val host = java.net.URI(baseUrl).host
                        if (!host.isNullOrBlank()) {
                            InetAddress.getAllByName(host)
                        }
                        val req = Request.Builder()
                            .url(baseUrl)
                            .head()
                            .build()
                        client.newCall(req).execute().close()
                    }
                }
            }
        }
    }
}
