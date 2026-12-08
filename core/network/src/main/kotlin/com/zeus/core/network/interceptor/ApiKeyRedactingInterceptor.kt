package com.zeus.core.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor

object SecretLogRedactor {
    private val querySecretRegex =
        Regex("""([?&](?:apikey|api_key|token|auth|pin|key)=)([^&\s]+)""", RegexOption.IGNORE_CASE)
    private val bearerRegex =
        Regex("""(Bearer\s+)([A-Za-z0-9\-._~+/]+=*)""", RegexOption.IGNORE_CASE)

    fun redact(message: String): String {
        val noQuery = querySecretRegex.replace(message) { match ->
            "${match.groupValues[1]}***REDACTED***"
        }
        return bearerRegex.replace(noQuery) { match ->
            "${match.groupValues[1]}***REDACTED***"
        }
    }

    fun createLoggingInterceptor(isDebug: Boolean): HttpLoggingInterceptor {
        val logger = HttpLoggingInterceptor.Logger { raw ->
            if (isDebug) {
                android.util.Log.d("ZeusHttp", redact(raw))
            }
        }
        return HttpLoggingInterceptor(logger).apply {
            level = if (isDebug) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("X-Api-Key")
        }
    }
}

class ZeusUserAgentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request().newBuilder()
            .header("User-Agent", "ZEUS-Olympus-Android/1.0")
            .header("Accept", "application/json")
            .build()
        return chain.proceed(req)
    }
}
