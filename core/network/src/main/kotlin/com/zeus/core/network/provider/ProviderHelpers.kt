package com.zeus.core.network.provider

import com.zeus.core.domain.model.TorrentStatus
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

internal fun createRetrofit(
    baseUrl: String,
    okHttpClient: OkHttpClient,
    json: Json,
): Retrofit {
    val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    return Retrofit.Builder()
        .baseUrl(normalized)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}

internal fun isPlayableMediaName(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".mp4") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".webm") ||
        lower.endsWith(".mov") ||
        lower.endsWith(".avi") ||
        lower.endsWith(".mp3") ||
        lower.endsWith(".flac") ||
        lower.endsWith(".m4a")
}

internal fun guessMimeType(name: String): String {
    val lower = name.lowercase()
    return when {
        lower.endsWith(".mp4") -> "video/mp4"
        lower.endsWith(".mkv") -> "video/x-matroska"
        lower.endsWith(".webm") -> "video/webm"
        lower.endsWith(".mov") -> "video/quicktime"
        lower.endsWith(".mp3") -> "audio/mpeg"
        lower.endsWith(".flac") -> "audio/flac"
        lower.endsWith(".zip") -> "application/zip"
        else -> "application/octet-stream"
    }
}

internal fun mapCommonStatus(raw: String?): TorrentStatus {
    val s = raw?.lowercase().orEmpty()
    return when {
        "cached" in s || "downloaded" in s || "ready" in s || "finished" in s || "completed" in s ->
            TorrentStatus.CACHED
        "download" in s || "active" in s || "running" in s -> TorrentStatus.DOWNLOADING
        "seed" in s -> TorrentStatus.SEEDING
        "error" in s || "dead" in s || "fail" in s || "virus" in s -> TorrentStatus.ERROR
        "queue" in s || "wait" in s || "magnet" in s -> TorrentStatus.QUEUED
        else -> TorrentStatus.CACHING
    }
}
