package com.zeus.core.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class ParsedEpisode(
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeEnd: Int? = null,
    val quality: String? = null,
    val language: String? = null,
    val releaseGroup: String? = null,
    val isMulti: Boolean = false,
)

@Immutable
data class Series(
    val id: String,
    val tmdbId: Int? = null,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val status: String? = null,
    val network: String? = null,
    val totalSeasons: Int = 0,
    val totalEpisodes: Int = 0,
    val watchedEpisodes: Int = 0,
    val inWatchlist: Boolean = false,
    val notifyNewEpisodes: Boolean = true,
    val castTop5: List<String> = emptyList(),
    val imdbId: String? = null,
    val tvdbId: Int? = null,
    val preferredSpeed: Float = 1.0f,
    val preferredAudioLang: String? = null,
    val addedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    val isMatched: Boolean get() = tmdbId != null
}

@Immutable
data class Season(
    val id: String,
    val seriesId: String,
    val seasonNumber: Int,
    val title: String? = null,
    val posterUrl: String? = null,
    val episodeCount: Int = 0,
    val airDateEpochMs: Long? = null,
)

@Immutable
data class EpisodeFile(
    val id: String,
    val episodeId: String,
    val fileId: String,
    val quality: String? = null,
    val language: String? = null,
)

@Immutable
data class Episode(
    val id: String,
    val seriesId: String,
    val seasonId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
    val airDateEpochMs: Long? = null,
    val runtimeMinutes: Int? = null,
    val fileId: String? = null,
    val watched: Boolean = false,
    val watchPositionMs: Long = 0L,
    val watchDurationMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val files: List<EpisodeFile> = emptyList(),
) {
    val progress: Float
        get() = if (watchDurationMs > 0L) {
            (watchPositionMs.toFloat() / watchDurationMs).coerceIn(0f, 1f)
        } else {
            0f
        }
}

@Immutable
data class ContinueWatchingItem(
    val episode: Episode,
    val seriesTitle: String,
    val backdropUrl: String?,
)

@Immutable
data class UpcomingEpisodeItem(
    val episode: Episode,
    val seriesTitle: String,
    val posterUrl: String?,
)

@Immutable
data class EpisodeContext(
    val seriesId: String,
    val seriesTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeId: String,
    val episodeTitle: String? = null,
    val fileHash: String = "",
)

@Immutable
data class TmdbSearchCandidate(
    val tmdbId: Int,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null,
    val popularity: Double = 0.0,
)

@Immutable
data class RssSeriesRule(
    val seriesId: String,
    val allowedDaysCsv: String = "", // empty = all days; e.g. "MON,THU"
    val blockedGroupsCsv: String = "", // e.g. "YIFY,BADGRP"
)

@Immutable
data class DuplicateFileGroup(
    val groupKey: String,
    val displayTitle: String,
    val entries: List<DuplicateFileEntry>,
)

@Immutable
data class DuplicateFileEntry(
    val id: String,
    val title: String,
    val sizeBytes: Long,
    val quality: String?,
    val source: String,
    val keepRecommended: Boolean,
)

@Immutable
data class RecheckSummary(
    val recoveredCount: Int,
    val unavailableCount: Int,
)

@Immutable
enum class SeriesSortOption {
    RECENTLY_ADDED,
    RECENTLY_WATCHED,
    TITLE_AZ,
    MOST_EPISODES,
}

@Immutable
enum class SeriesFilterOption {
    ALL,
    WATCHING,
    COMPLETED,
    WATCHLIST,
    NOT_STARTED,
}
