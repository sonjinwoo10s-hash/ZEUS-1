package com.zeus.core.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    ARABIC("ar"),
}

@Immutable
@Serializable
enum class DefaultPlayerMode {
    BUILT_IN,
    VLC,
    MX_PLAYER,
    SYSTEM_CHOOSER,
}

@Immutable
@Serializable
enum class PreferredQuality(val label: String) {
    ANY("Any"),
    Q_720P("720p"),
    Q_1080P("1080p"),
    Q_2160P("2160p"),
}

@Immutable
@Serializable
data class ZeusSettings(
    val hasCompletedOnboarding: Boolean = false,
    val wifiOnlyDownloads: Boolean = false,
    val batteryNotLowRequired: Boolean = true,
    val autoDownloadOnCached: Boolean = true,
    val maxConcurrentDownloads: Int = 2,
    val connectionsPerFile: Int = 4,
    val notificationsEnabled: Boolean = true,
    val newEpisodeAlertsEnabled: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val resumePlaybackEnabled: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val defaultPlayerMode: DefaultPlayerMode = DefaultPlayerMode.BUILT_IN,
    val preferredAudioLanguage: String = "en",
    val preferredQuality: PreferredQuality = PreferredQuality.Q_1080P,
    val rssFeeds: List<String> = emptyList(),
    val rssCheckIntervalMinutes: Int = 30,
    val tmdbApiKey: String = "",
    val subtitleFontSizeSp: Float = 18f,
    val subtitleColorHex: Long = 0xFFF4F1EA,
    val subtitleBgAlpha: Float = 0.65f,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val activeAccountId: String? = null,
)

@Immutable
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>

    data class Success<T>(val data: T) : UiState<T>

    data class Empty(val messageKey: String = "empty") : UiState<Nothing>

    data class Error(val message: String, val cause: Throwable? = null) : UiState<Nothing>
}
