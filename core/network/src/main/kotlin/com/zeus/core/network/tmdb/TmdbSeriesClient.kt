package com.zeus.core.network.tmdb

import com.zeus.core.domain.model.TmdbSearchCandidate
import com.zeus.core.network.provider.createRetrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class TmdbTvSearchPageDto(
    val results: List<TmdbTvSearchResultDto> = emptyList(),
)

@Serializable
data class TmdbTvSearchResultDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    val popularity: Double = 0.0,
)

@Serializable
data class TmdbGenreDto(val id: Int = 0, val name: String = "")

@Serializable
data class TmdbNetworkDto(val id: Int = 0, val name: String = "")

@Serializable
data class TmdbSeasonSummaryDto(
    val id: Int = 0,
    @SerialName("season_number") val seasonNumber: Int = 0,
    val name: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("episode_count") val episodeCount: Int = 0,
    @SerialName("air_date") val airDate: String? = null,
)

@Serializable
data class TmdbTvDetailDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    val status: String? = null,
    @SerialName("number_of_seasons") val numberOfSeasons: Int = 0,
    @SerialName("number_of_episodes") val numberOfEpisodes: Int = 0,
    val genres: List<TmdbGenreDto> = emptyList(),
    val networks: List<TmdbNetworkDto> = emptyList(),
    val seasons: List<TmdbSeasonSummaryDto> = emptyList(),
)

@Serializable
data class TmdbEpisodeDto(
    val id: Int = 0,
    @SerialName("season_number") val seasonNumber: Int = 0,
    @SerialName("episode_number") val episodeNumber: Int = 0,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    val runtime: Int? = null,
)

@Serializable
data class TmdbSeasonDetailDto(
    val id: Int = 0,
    @SerialName("season_number") val seasonNumber: Int = 0,
    val name: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    val episodes: List<TmdbEpisodeDto> = emptyList(),
)

@Serializable
data class TmdbExternalIdsDto(
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("tvdb_id") val tvdbId: Int? = null,
)

@Serializable
data class TmdbCastDto(val name: String = "")

@Serializable
data class TmdbCreditsDto(val cast: List<TmdbCastDto> = emptyList())

interface TmdbTvApi {
    @GET("search/tv")
    suspend fun searchTv(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
    ): TmdbTvSearchPageDto

    @GET("tv/{id}")
    suspend fun getTvDetail(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String,
    ): TmdbTvDetailDto

    @GET("tv/{id}/season/{seasonNumber}")
    suspend fun getSeason(
        @Path("id") id: Int,
        @Path("seasonNumber") seasonNumber: Int,
        @Query("api_key") apiKey: String,
    ): TmdbSeasonDetailDto

    @GET("tv/{id}/external_ids")
    suspend fun getExternalIds(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String,
    ): TmdbExternalIdsDto

    @GET("tv/{id}/credits")
    suspend fun getCredits(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String,
    ): TmdbCreditsDto
}

@Singleton
class TmdbSeriesClient(
    okHttpClient: OkHttpClient,
    json: Json,
    baseUrl: String,
) {
    @Inject
    constructor(okHttpClient: OkHttpClient, json: Json) : this(
        okHttpClient,
        json,
        "https://api.themoviedb.org/3/",
    )

    private val api: TmdbTvApi = createRetrofit(baseUrl, okHttpClient, json).create(TmdbTvApi::class.java)
    private val rateMutex = Mutex()
    private val requestTimestamps = ArrayDeque<Long>()

    private suspend fun throttle() {
        rateMutex.withLock {
            val now = System.currentTimeMillis()
            while (requestTimestamps.isNotEmpty() && now - requestTimestamps.first() > 10_000L) {
                requestTimestamps.removeFirst()
            }
            if (requestTimestamps.size >= 38) {
                val waitMs = 10_000L - (now - requestTimestamps.first()) + 50L
                if (waitMs > 0L) delay(waitMs)
            }
            requestTimestamps.addLast(System.currentTimeMillis())
        }
    }

    suspend fun searchTv(apiKey: String, query: String, year: Int? = null): List<TmdbSearchCandidate> {
        if (apiKey.isBlank()) return emptyList()
        throttle()
        val results = api.searchTv(apiKey, query).results
        val mapped = results.map { dto ->
            val parsedYear = dto.firstAirDate?.take(4)?.toIntOrNull()
            TmdbSearchCandidate(
                tmdbId = dto.id,
                title = dto.name,
                originalTitle = dto.originalName,
                year = parsedYear,
                posterUrl = dto.posterPath?.let { "$IMAGE_BASE_W500$it" },
                backdropUrl = dto.backdropPath?.let { "$IMAGE_BASE_W780$it" },
                overview = dto.overview,
                popularity = dto.popularity,
            )
        }
        return if (year != null) {
            val filtered = mapped.filter { c ->
                val cYear = c.year
                cYear == null || abs(cYear - year) <= 1
            }
            filtered.ifEmpty { mapped }
        } else {
            mapped
        }
    }

    fun pickBestCandidate(
        queryTitle: String,
        year: Int?,
        candidates: List<TmdbSearchCandidate>,
    ): TmdbSearchCandidate? {
        if (candidates.isEmpty()) return null
        val normQuery = queryTitle.lowercase().trim()
        return candidates.maxByOrNull { c ->
            val exactBonus = if (c.title.lowercase().trim() == normQuery ||
                c.originalTitle?.lowercase()?.trim() == normQuery
            ) {
                10_000.0
            } else if (c.title.lowercase().contains(normQuery)) {
                3_000.0
            } else {
                0.0
            }
            val cYear = c.year
            val yearBonus = when {
                year == null || cYear == null -> 0.0
                cYear == year -> 2_000.0
                abs(cYear - year) == 1 -> 800.0
                else -> -1_500.0
            }
            exactBonus + yearBonus + c.popularity
        }
    }

    suspend fun fetchFullSeries(apiKey: String, tmdbId: Int): TmdbFetchedBundle {
        throttle()
        val detail = api.getTvDetail(tmdbId, apiKey)
        throttle()
        val externalIds = runCatching { api.getExternalIds(tmdbId, apiKey) }.getOrNull()
        throttle()
        val credits = runCatching { api.getCredits(tmdbId, apiKey) }.getOrNull()

        val seasons = mutableListOf<TmdbSeasonDetailDto>()
        val targetSeasons = detail.seasons.filter { it.seasonNumber > 0 }.take(15)
        for (summary in targetSeasons) {
            delay(250L)
            throttle()
            runCatching { api.getSeason(tmdbId, summary.seasonNumber, apiKey) }
                .onSuccess { seasons += it }
        }
        return TmdbFetchedBundle(
            detail = detail,
            externalIds = externalIds,
            castTop5 = credits?.cast.orEmpty().take(5).map { it.name },
            seasons = seasons,
        )
    }

    suspend fun fetchSeason(apiKey: String, tmdbId: Int, seasonNumber: Int): TmdbSeasonDetailDto {
        throttle()
        return api.getSeason(tmdbId, seasonNumber, apiKey)
    }

    companion object {
        const val IMAGE_BASE_W500 = "https://image.tmdb.org/t/p/w500"
        const val IMAGE_BASE_W780 = "https://image.tmdb.org/t/p/w780"
    }
}

data class TmdbFetchedBundle(
    val detail: TmdbTvDetailDto,
    val externalIds: TmdbExternalIdsDto?,
    val castTop5: List<String>,
    val seasons: List<TmdbSeasonDetailDto>,
)
