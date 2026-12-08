package com.zeus.core.data.repository

import com.zeus.core.data.db.ContinueWatchingHiddenDao
import com.zeus.core.data.db.ContinueWatchingHiddenEntity
import com.zeus.core.data.db.EpisodeDao
import com.zeus.core.data.db.EpisodeEntity
import com.zeus.core.data.db.EpisodeFileDao
import com.zeus.core.data.db.EpisodeFileEntity
import com.zeus.core.data.db.RssSeriesRuleDao
import com.zeus.core.data.db.RssSeriesRuleEntity
import com.zeus.core.data.db.SeasonDao
import com.zeus.core.data.db.SeasonEntity
import com.zeus.core.data.db.SeriesDao
import com.zeus.core.data.db.SeriesEntity
import com.zeus.core.data.db.SubtitleOffsetDao
import com.zeus.core.data.db.SubtitleOffsetEntity
import com.zeus.core.data.db.TmdbCacheDao
import com.zeus.core.data.db.TmdbCacheEntity
import com.zeus.core.data.db.TorrentDao
import com.zeus.core.data.db.WatchlistDao
import com.zeus.core.data.db.WatchlistEntity
import com.zeus.core.data.db.toDomain
import com.zeus.core.domain.model.ContinueWatchingItem
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.ParsedEpisode
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.Season
import com.zeus.core.domain.model.Series
import com.zeus.core.domain.model.SeriesFilterOption
import com.zeus.core.domain.model.SeriesSortOption
import com.zeus.core.domain.model.TmdbSearchCandidate
import com.zeus.core.domain.model.UpcomingEpisodeItem
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SeriesRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.network.tmdb.TmdbCastDto
import com.zeus.core.network.tmdb.TmdbCreditsDto
import com.zeus.core.network.tmdb.TmdbExternalIdsDto
import com.zeus.core.network.tmdb.TmdbFetchedBundle
import com.zeus.core.network.tmdb.TmdbSeriesClient
import com.zeus.core.network.tmdb.TmdbTvDetailDto
import com.zeus.core.network.tmdb.TmdbSeasonDetailDto
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class CachedTmdbPayload(
    val detail: TmdbTvDetailDto,
    val externalIds: TmdbExternalIdsDto? = null,
    val castTop5: List<String> = emptyList(),
    val seasons: List<TmdbSeasonDetailDto> = emptyList(),
)

@Singleton
class SeriesRepositoryImpl @Inject constructor(
    private val seriesDao: SeriesDao,
    private val seasonDao: SeasonDao,
    private val episodeDao: EpisodeDao,
    private val episodeFileDao: EpisodeFileDao,
    private val watchlistDao: WatchlistDao,
    private val rssRuleDao: RssSeriesRuleDao,
    private val tmdbCacheDao: TmdbCacheDao,
    private val subtitleOffsetDao: SubtitleOffsetDao,
    private val hiddenDao: ContinueWatchingHiddenDao,
    private val torrentDao: TorrentDao,
    private val tmdbClient: TmdbSeriesClient,
    private val debridRepository: DebridRepository,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
) : SeriesRepository {

    override fun observeSeriesGrid(
        query: String,
        sort: SeriesSortOption,
        filter: SeriesFilterOption,
    ): Flow<List<Series>> = combine(
        seriesDao.observeAll(),
        episodeDao.observeAll(),
        watchlistDao.observeAll(),
    ) { seriesList, allEpisodes, watchlistList ->
        val watchlistById = watchlistList.associateBy { it.seriesId }
        val episodesBySeries = allEpisodes.groupBy { it.seriesId }
        val normQuery = query.trim().lowercase()

        val mapped = seriesList.map { s ->
            val eps = episodesBySeries[s.id].orEmpty()
            val watchedCount = eps.count { it.watched }
            val actualCount = eps.size.takeIf { it > 0 }
            s.toDomain(
                watchedEpisodes = watchedCount,
                actualTotalEpisodes = actualCount,
                watchlist = watchlistById[s.id],
            )
        }.filter { s ->
            val matchesQuery = normQuery.isBlank() ||
                s.title.lowercase().contains(normQuery) ||
                (s.originalTitle?.lowercase()?.contains(normQuery) == true)
            val matchesFilter = when (filter) {
                SeriesFilterOption.ALL -> true
                SeriesFilterOption.WATCHLIST -> s.inWatchlist
                SeriesFilterOption.COMPLETED -> s.totalEpisodes > 0 && s.watchedEpisodes >= s.totalEpisodes
                SeriesFilterOption.NOT_STARTED -> s.watchedEpisodes == 0
                SeriesFilterOption.WATCHING -> s.watchedEpisodes > 0 && s.watchedEpisodes < s.totalEpisodes
            }
            matchesQuery && matchesFilter
        }

        val lastWatchedBySeries = episodesBySeries.mapValues { (_, eps) ->
            eps.maxOfOrNull { it.updatedAt } ?: 0L
        }

        when (sort) {
            SeriesSortOption.RECENTLY_ADDED -> mapped.sortedByDescending { it.addedAtEpochMs }
            SeriesSortOption.RECENTLY_WATCHED -> mapped.sortedByDescending {
                lastWatchedBySeries[it.id] ?: it.updatedAtEpochMs
            }

            SeriesSortOption.TITLE_AZ -> mapped.sortedBy { it.title.lowercase() }
            SeriesSortOption.MOST_EPISODES -> mapped.sortedByDescending { it.totalEpisodes }
        }
    }

    override fun observeSeriesById(seriesId: String): Flow<Series?> = combine(
        seriesDao.observeById(seriesId),
        episodeDao.observeBySeries(seriesId, null),
        watchlistDao.observeAll(),
    ) { entity, episodes, watchlists ->
        entity?.toDomain(
            watchedEpisodes = episodes.count { it.watched },
            actualTotalEpisodes = episodes.size.takeIf { it > 0 },
            watchlist = watchlists.firstOrNull { it.seriesId == seriesId },
        )
    }

    override fun observeSeasons(seriesId: String): Flow<List<Season>> =
        seasonDao.observeBySeries(seriesId).map { list -> list.map { it.toDomain() } }

    override fun observeEpisodes(seriesId: String, seasonNumber: Int?): Flow<List<Episode>> = combine(
        episodeDao.observeBySeries(seriesId, seasonNumber),
        episodeFileDao.observeAll(),
    ) { episodes, files ->
        val filesByEp = files.groupBy { it.episodeId }
        episodes.map { ep ->
            ep.toDomain(files = filesByEp[ep.id].orEmpty().map { it.toDomain() })
        }
    }

    override fun observeEpisode(
        seriesId: String,
        seasonNumber: Int,
        episodeNumber: Int,
    ): Flow<Episode?> = combine(
        episodeDao.observeSingle(seriesId, seasonNumber, episodeNumber),
        episodeFileDao.observeAll(),
    ) { ep, files ->
        ep?.let { entity ->
            entity.toDomain(files.filter { it.episodeId == entity.id }.map { it.toDomain() })
        }
    }

    override fun observeContinueWatching(limit: Int): Flow<List<ContinueWatchingItem>> = combine(
        episodeDao.observeAll(),
        seriesDao.observeAll(),
        hiddenDao.observeActiveHidden(System.currentTimeMillis()),
        episodeFileDao.observeAll(),
    ) { allEpisodes, allSeries, hiddenList, allFiles ->
        val hiddenIds = hiddenList.map { it.episodeId }.toSet()
        val seriesMap = allSeries.associateBy { it.id }
        val filesByEp = allFiles.groupBy { it.episodeId }
        buildContinueWatchingList(
            episodes = allEpisodes,
            seriesMap = seriesMap,
            hiddenIds = hiddenIds,
            filesByEp = filesByEp,
            limit = limit,
        )
    }

    override fun observeUpcomingCalendar(daysAhead: Int): Flow<List<UpcomingEpisodeItem>> {
        val now = System.currentTimeMillis()
        val startOfToday = now - (now % DAY_MS)
        val endMs = startOfToday + daysAhead.coerceIn(1, 90) * DAY_MS
        return combine(
            episodeDao.observeUpcomingBetween(startOfToday, endMs),
            seriesDao.observeAll(),
        ) { episodes, seriesList ->
            val seriesMap = seriesList.associateBy { it.id }
            episodes.mapNotNull { ep ->
                val s = seriesMap[ep.seriesId] ?: return@mapNotNull null
                UpcomingEpisodeItem(
                    episode = ep.toDomain(),
                    seriesTitle = s.title,
                    posterUrl = s.posterUrl,
                )
            }
        }
    }

    override fun observeNewEpisodesTodayCount(): Flow<Int> {
        val now = System.currentTimeMillis()
        val startOfToday = now - (now % DAY_MS)
        val endOfToday = startOfToday + DAY_MS - 1L
        return episodeDao.observeCountAiringBetween(startOfToday, endOfToday)
    }

    override suspend fun importParsedFiles(items: List<Pair<String, ParsedEpisode>>): Result<List<Series>> =
        runCatching {
            val apiKey = settingsRepository.settings.first().tmdbApiKey.trim()
            val grouped = items.groupBy { (_, parsed) ->
                val titleKey = parsed.title.lowercase().trim()
                val yearKey = parsed.year?.toString().orEmpty()
                "$titleKey|$yearKey"
            }

            val createdOrUpdated = mutableListOf<Series>()
            val now = System.currentTimeMillis()

            for ((groupKey, groupItems) in grouped) {
                val sample = groupItems.first().second
                var seriesId = "local_${abs(groupKey.hashCode())}"
                var tmdbId: Int? = null
                var fetchedBundle: TmdbFetchedBundle? = null

                // Check existing local series by title or TMDB
                val existingAll = seriesDao.getAllOnce()
                val existingMatch = existingAll.firstOrNull {
                    it.title.equals(sample.title, ignoreCase = true) &&
                        (sample.year == null || it.year == null || it.year == sample.year)
                }
                if (existingMatch != null) {
                    seriesId = existingMatch.id
                    tmdbId = existingMatch.tmdbId
                }

                if (tmdbId == null && apiKey.isNotBlank()) {
                    val candidates = runCatching {
                        tmdbClient.searchTv(apiKey, sample.title, sample.year)
                    }.getOrDefault(emptyList())
                    val best = tmdbClient.pickBestCandidate(sample.title, sample.year, candidates)
                    if (best != null) {
                        tmdbId = best.tmdbId
                        val byTmdb = seriesDao.getByTmdbId(best.tmdbId)
                        seriesId = byTmdb?.id ?: "tmdb_${best.tmdbId}"
                    }
                }

                if (tmdbId != null) {
                    fetchedBundle = fetchWithCache(apiKey, tmdbId)
                }

                if (fetchedBundle != null) {
                    applyTmdbBundleToDb(seriesId, fetchedBundle, existingMatch, now)
                } else if (existingMatch == null) {
                    seriesDao.upsert(
                        SeriesEntity(
                            id = seriesId,
                            tmdbId = tmdbId,
                            title = sample.title.ifBlank { "Unknown Series" },
                            year = sample.year,
                            addedAt = now,
                            updatedAt = now,
                        ),
                    )
                }

                // Upsert seasons & episodes from files
                for ((fileRef, parsed) in groupItems) {
                    val sNum = parsed.season ?: 1
                    val startEp = parsed.episode ?: 1
                    val epEnd = parsed.episodeEnd
                    val endEp = if (parsed.isMulti && epEnd != null && epEnd >= startEp) {
                        epEnd
                    } else {
                        startEp
                    }

                    val seasonId = "${seriesId}_S${sNum.toString().padStart(2, '0')}"
                    if (seasonDao.getBySeriesAndNumber(seriesId, sNum) == null) {
                        seasonDao.upsert(
                            SeasonEntity(
                                id = seasonId,
                                seriesId = seriesId,
                                seasonNumber = sNum,
                                title = "Season $sNum",
                                episodeCount = endEp,
                            ),
                        )
                    }

                    for (epNum in startEp..endEp) {
                        val epId = "${seriesId}_S${sNum.toString().padStart(2, '0')}E${epNum.toString().padStart(2, '0')}"
                        val existingEp = episodeDao.getById(epId)
                        if (existingEp == null) {
                            episodeDao.upsert(
                                EpisodeEntity(
                                    id = epId,
                                    seriesId = seriesId,
                                    seasonId = seasonId,
                                    seasonNumber = sNum,
                                    episodeNumber = epNum,
                                    title = "Episode $epNum",
                                    fileId = fileRef,
                                    updatedAt = now,
                                ),
                            )
                        } else {
                            episodeDao.upsert(
                                existingEp.copy(
                                    fileId = fileRef,
                                    updatedAt = now,
                                ),
                            )
                        }

                        episodeFileDao.upsert(
                            EpisodeFileEntity(
                                id = "${epId}_${abs(fileRef.hashCode())}",
                                episodeId = epId,
                                fileId = fileRef,
                                quality = parsed.quality,
                                language = parsed.language,
                            ),
                        )
                    }
                }

                seriesDao.getById(seriesId)?.let { entity ->
                    createdOrUpdated += entity.toDomain()
                }
            }
            createdOrUpdated
        }

    override suspend fun searchTmdbCandidates(
        query: String,
        year: Int?,
    ): Result<List<TmdbSearchCandidate>> = runCatching {
        val apiKey = settingsRepository.settings.first().tmdbApiKey.trim()
        if (apiKey.isBlank()) error("Add your TMDB API key in Settings to search online metadata")
        tmdbClient.searchTv(apiKey, query, year)
    }

    override suspend fun fixSeriesMatch(seriesId: String, tmdbId: Int): Result<Series> = runCatching {
        val apiKey = settingsRepository.settings.first().tmdbApiKey.trim()
        if (apiKey.isBlank()) error("TMDB API key not configured")
        val existing = seriesDao.getById(seriesId) ?: error("Series not found")
        val bundle = fetchWithCache(apiKey, tmdbId, forceNetwork = true)
            ?: error("Unable to fetch TMDB metadata for ID $tmdbId")
        val now = System.currentTimeMillis()
        applyTmdbBundleToDb(seriesId, bundle, existing, now)
        seriesDao.getById(seriesId)?.toDomain() ?: error("Series update failed")
    }

    override suspend fun refreshSeriesMetadata(seriesId: String): Result<Series> = runCatching {
        val existing = seriesDao.getById(seriesId) ?: error("Series not found")
        val tmdbId = existing.tmdbId ?: return@runCatching existing.toDomain()
        val apiKey = settingsRepository.settings.first().tmdbApiKey.trim()
        if (apiKey.isBlank()) return@runCatching existing.toDomain()
        val bundle = fetchWithCache(apiKey, tmdbId, forceNetwork = true)
            ?: return@runCatching existing.toDomain()
        applyTmdbBundleToDb(seriesId, bundle, existing, System.currentTimeMillis())
        seriesDao.getById(seriesId)?.toDomain() ?: existing.toDomain()
    }

    override suspend fun toggleWatchlist(seriesId: String) {
        val existing = watchlistDao.getBySeriesId(seriesId)
        if (existing != null) {
            watchlistDao.deleteBySeriesId(seriesId)
        } else {
            watchlistDao.upsert(
                WatchlistEntity(
                    seriesId = seriesId,
                    addedAt = System.currentTimeMillis(),
                    notifyNewEpisodes = true,
                ),
            )
        }
    }

    override suspend fun setNotifyNewEpisodes(seriesId: String, enabled: Boolean) {
        if (watchlistDao.getBySeriesId(seriesId) == null) {
            watchlistDao.upsert(
                WatchlistEntity(
                    seriesId = seriesId,
                    addedAt = System.currentTimeMillis(),
                    notifyNewEpisodes = enabled,
                ),
            )
        } else {
            watchlistDao.setNotify(seriesId, enabled)
        }
    }

    override suspend fun markEpisodeWatched(episodeId: String, watched: Boolean) {
        episodeDao.markWatched(episodeId, watched, System.currentTimeMillis())
    }

    override suspend fun markEpisodesWatched(episodeIds: List<String>, watched: Boolean) {
        if (episodeIds.isEmpty()) return
        episodeDao.markWatchedBatch(episodeIds, watched, System.currentTimeMillis())
    }

    override suspend fun unlinkEpisodeFile(episodeId: String) {
        episodeFileDao.deleteByEpisode(episodeId)
        episodeDao.unlinkFile(episodeId, System.currentTimeMillis())
    }

    override suspend fun updateEpisodeWatchProgress(
        episodeId: String,
        positionMs: Long,
        durationMs: Long,
        onExit: Boolean,
    ) {
        val existing = episodeDao.getById(episodeId) ?: return
        val outcome = computeWatchProgressOutcome(
            positionMs = positionMs,
            durationMs = durationMs,
            alreadyWatched = existing.watched,
        )
        if (outcome.ignoreShortSession) return
        episodeDao.updateWatchProgress(
            episodeId = episodeId,
            positionMs = outcome.storedPositionMs,
            durationMs = durationMs.coerceAtLeast(existing.watchDurationMs),
            watched = outcome.watched,
            updatedAt = System.currentTimeMillis(),
        )
        if (outcome.watched) {
            hiddenDao.unhide(episodeId)
        }
    }

    override suspend fun dismissContinueWatching(episodeId: String) {
        hiddenDao.upsert(
            ContinueWatchingHiddenEntity(
                episodeId = episodeId,
                hiddenUntilMs = System.currentTimeMillis() + SEVEN_DAYS_MS,
            ),
        )
    }

    override suspend fun findAdjacentEpisode(
        seriesId: String,
        seasonNumber: Int,
        episodeNumber: Int,
        next: Boolean,
    ): Episode? {
        val all = episodeDao.getBySeriesOnce(seriesId)
        val idx = all.indexOfFirst { it.seasonNumber == seasonNumber && it.episodeNumber == episodeNumber }
        if (idx == -1) return null
        val target = if (next) all.getOrNull(idx + 1) else all.getOrNull(idx - 1)
        return target?.let { entity ->
            val files = episodeFileDao.getByEpisode(entity.id).map { it.toDomain() }
            entity.toDomain(files)
        }
    }

    override suspend fun resolveEpisodeStreamUrl(episodeId: String): Result<String> = runCatching {
        val ep = episodeDao.getById(episodeId) ?: error("Episode not found")
        val fileRef = ep.fileId ?: episodeFileDao.getByEpisode(episodeId).firstOrNull()?.fileId
            ?: error("No file linked to this episode")

        if (fileRef.startsWith("http://", true) ||
            fileRef.startsWith("https://", true) ||
            fileRef.startsWith("content://", true) ||
            fileRef.startsWith("file://", true)
        ) {
            return@runCatching fileRef
        }
        val parts = fileRef.split("::", limit = 2)
        val torrentId = parts[0]
        val subFileId = parts.getOrNull(1)
        debridRepository.resolvePlayableLink(torrentId, subFileId).getOrThrow()
    }

    override suspend fun setSeriesPlaybackPrefs(
        seriesId: String,
        speed: Float?,
        audioLang: String?,
    ) {
        seriesDao.updatePlaybackPrefs(
            seriesId = seriesId,
            speed = speed,
            audioLang = audioLang,
            updatedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun getSubtitleOffsetMs(fileHash: String): Long {
        if (fileHash.isBlank()) return 0L
        return subtitleOffsetDao.getOffset(fileHash) ?: 0L
    }

    override suspend fun setSubtitleOffsetMs(fileHash: String, offsetMs: Long) {
        if (fileHash.isBlank()) return
        subtitleOffsetDao.upsert(SubtitleOffsetEntity(fileHash = fileHash, offsetMs = offsetMs))
    }

    override suspend fun getRssRule(seriesId: String): RssSeriesRule =
        rssRuleDao.getBySeriesId(seriesId)?.toDomain() ?: RssSeriesRule(seriesId = seriesId)

    override suspend fun saveRssRule(rule: RssSeriesRule) {
        rssRuleDao.upsert(
            RssSeriesRuleEntity(
                seriesId = rule.seriesId,
                allowedDaysCsv = rule.allowedDaysCsv,
                blockedGroupsCsv = rule.blockedGroupsCsv,
            ),
        )
    }

    override suspend fun refreshWatchlistCalendar(): Result<Int> = runCatching {
        val apiKey = settingsRepository.settings.first().tmdbApiKey.trim()
        if (apiKey.isBlank()) return@runCatching 0
        val watchlist = watchlistDao.getAllOnce()
        var refreshed = 0
        for (entry in watchlist) {
            val series = seriesDao.getById(entry.seriesId) ?: continue
            val tmdbId = series.tmdbId ?: continue
            val bundle = fetchWithCache(apiKey, tmdbId, forceNetwork = true) ?: continue
            applyTmdbBundleToDb(series.id, bundle, series, System.currentTimeMillis())
            refreshed++
        }
        refreshed
    }

    private suspend fun fetchWithCache(
        apiKey: String,
        tmdbId: Int,
        forceNetwork: Boolean = false,
    ): TmdbFetchedBundle? {
        val now = System.currentTimeMillis()
        if (!forceNetwork) {
            val cached = tmdbCacheDao.getByTmdbId(tmdbId)
            if (cached != null && now - cached.cachedAtEpochMs <= TMDB_CACHE_TTL_MS) {
                val parsed = runCatching {
                    json.decodeFromString<CachedTmdbPayload>(cached.payloadJson)
                }.getOrNull()
                if (parsed != null) {
                    return TmdbFetchedBundle(
                        detail = parsed.detail,
                        externalIds = parsed.externalIds,
                        castTop5 = parsed.castTop5,
                        seasons = parsed.seasons,
                    )
                }
            }
        }

        if (apiKey.isBlank()) return null
        val fresh = runCatching { tmdbClient.fetchFullSeries(apiKey, tmdbId) }.getOrNull()
            ?: return tmdbCacheDao.getByTmdbId(tmdbId)?.let { cached ->
                runCatching { json.decodeFromString<CachedTmdbPayload>(cached.payloadJson) }.getOrNull()?.let {
                    TmdbFetchedBundle(it.detail, it.externalIds, it.castTop5, it.seasons)
                }
            }

        val payload = CachedTmdbPayload(
            detail = fresh.detail,
            externalIds = fresh.externalIds,
            castTop5 = fresh.castTop5,
            seasons = fresh.seasons,
        )
        tmdbCacheDao.upsert(
            TmdbCacheEntity(
                tmdbId = tmdbId,
                payloadJson = json.encodeToString(payload),
                cachedAtEpochMs = now,
            ),
        )
        return fresh
    }

    private suspend fun applyTmdbBundleToDb(
        seriesId: String,
        bundle: TmdbFetchedBundle,
        existing: SeriesEntity?,
        now: Long,
    ) {
        val detail = bundle.detail
        val year = detail.firstAirDate?.take(4)?.toIntOrNull() ?: existing?.year
        val posterUrl = detail.posterPath?.let { "${TmdbSeriesClient.IMAGE_BASE_W500}$it" } ?: existing?.posterUrl
        val backdropUrl = detail.backdropPath?.let { "${TmdbSeriesClient.IMAGE_BASE_W780}$it" } ?: existing?.backdropUrl

        seriesDao.upsert(
            SeriesEntity(
                id = seriesId,
                tmdbId = detail.id,
                title = detail.name.ifBlank { existing?.title ?: "Untitled" },
                originalTitle = detail.originalName ?: existing?.originalTitle,
                year = year,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                overview = detail.overview ?: existing?.overview,
                genres = detail.genres.joinToString(", ") { it.name }.ifBlank { existing?.genres },
                status = detail.status ?: existing?.status,
                network = detail.networks.firstOrNull()?.name ?: existing?.network,
                totalSeasons = detail.numberOfSeasons,
                totalEpisodes = detail.numberOfEpisodes,
                castTop5 = bundle.castTop5.joinToString(" | ").ifBlank { existing?.castTop5 },
                imdbId = bundle.externalIds?.imdbId ?: existing?.imdbId,
                tvdbId = bundle.externalIds?.tvdbId ?: existing?.tvdbId,
                preferredSpeed = existing?.preferredSpeed ?: 1.0f,
                preferredAudioLang = existing?.preferredAudioLang,
                addedAt = existing?.addedAt ?: now,
                updatedAt = now,
            ),
        )

        val seasonEntities = bundle.seasons.map { sDto ->
            val seasonId = "${seriesId}_S${sDto.seasonNumber.toString().padStart(2, '0')}"
            SeasonEntity(
                id = seasonId,
                seriesId = seriesId,
                seasonNumber = sDto.seasonNumber,
                title = sDto.name ?: "Season ${sDto.seasonNumber}",
                posterUrl = sDto.posterPath?.let { "${TmdbSeriesClient.IMAGE_BASE_W500}$it" } ?: posterUrl,
                episodeCount = sDto.episodes.size,
                airDate = parseIsoDateEpochMs(sDto.airDate),
            )
        }
        if (seasonEntities.isNotEmpty()) {
            seasonDao.upsertAll(seasonEntities)
        }

        val existingEpisodes = episodeDao.getBySeriesOnce(seriesId).associateBy {
            it.seasonNumber to it.episodeNumber
        }
        val mergedEpisodes = mutableListOf<EpisodeEntity>()
        for (sDto in bundle.seasons) {
            val seasonId = "${seriesId}_S${sDto.seasonNumber.toString().padStart(2, '0')}"
            for (eDto in sDto.episodes) {
                val prev = existingEpisodes[sDto.seasonNumber to eDto.episodeNumber]
                val epId = prev?.id ?: "${seriesId}_S${sDto.seasonNumber.toString().padStart(2, '0')}E${eDto.episodeNumber.toString().padStart(2, '0')}"
                mergedEpisodes += EpisodeEntity(
                    id = epId,
                    seriesId = seriesId,
                    seasonId = seasonId,
                    seasonNumber = sDto.seasonNumber,
                    episodeNumber = eDto.episodeNumber,
                    title = eDto.name ?: prev?.title ?: "Episode ${eDto.episodeNumber}",
                    overview = eDto.overview ?: prev?.overview,
                    stillUrl = eDto.stillPath?.let { "${TmdbSeriesClient.IMAGE_BASE_W500}$it" } ?: prev?.stillUrl,
                    airDate = parseIsoDateEpochMs(eDto.airDate) ?: prev?.airDate,
                    runtimeMinutes = eDto.runtime ?: prev?.runtimeMinutes,
                    fileId = prev?.fileId,
                    watched = prev?.watched ?: false,
                    watchPositionMs = prev?.watchPositionMs ?: 0L,
                    watchDurationMs = prev?.watchDurationMs ?: 0L,
                    updatedAt = prev?.updatedAt ?: now,
                )
            }
        }
        if (mergedEpisodes.isNotEmpty()) {
            episodeDao.upsertAll(mergedEpisodes)
        }
    }

    companion object {
        private const val DAY_MS = 86_400_000L
        private const val SEVEN_DAYS_MS = 7L * DAY_MS
        private const val TMDB_CACHE_TTL_MS = 30L * DAY_MS

        fun parseIsoDateEpochMs(iso: String?): Long? {
            if (iso.isNullOrBlank()) return null
            return runCatching {
                LocalDate.parse(iso.take(10))
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
        }

        /**
         * Pure business rule helper for 90% auto-watched / <5% ignore rule (unit-tested).
         */
        fun computeWatchProgressOutcome(
            positionMs: Long,
            durationMs: Long,
            alreadyWatched: Boolean,
        ): WatchProgressOutcome {
            if (durationMs <= 0L) {
                return WatchProgressOutcome(
                    storedPositionMs = positionMs,
                    watched = alreadyWatched,
                    ignoreShortSession = true,
                )
            }
            val pct = positionMs.toFloat() / durationMs.toFloat()
            if (pct < 0.05f && !alreadyWatched) {
                return WatchProgressOutcome(
                    storedPositionMs = 0L,
                    watched = false,
                    ignoreShortSession = true,
                )
            }
            val autoWatched = alreadyWatched || pct >= 0.90f
            return WatchProgressOutcome(
                storedPositionMs = if (pct >= 0.90f) durationMs else positionMs,
                watched = autoWatched,
                ignoreShortSession = false,
            )
        }

        /**
         * Pure Continue Watching selector & ordering helper (unit-tested).
         */
        fun buildContinueWatchingList(
            episodes: List<EpisodeEntity>,
            seriesMap: Map<String, SeriesEntity>,
            hiddenIds: Set<String>,
            filesByEp: Map<String, List<EpisodeFileEntity>>,
            limit: Int,
        ): List<ContinueWatchingItem> {
            val bySeries = episodes.groupBy { it.seriesId }
            val candidates = mutableListOf<Pair<Long, ContinueWatchingItem>>()

            for ((seriesId, seriesEps) in bySeries) {
                val series = seriesMap[seriesId] ?: continue
                val ordered = seriesEps.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

                // 1) In-progress episode takes top priority
                val inProgress = ordered
                    .filter { !it.watched && it.watchPositionMs > 0L && it.id !in hiddenIds }
                    .maxByOrNull { it.updatedAt }

                val chosen = inProgress ?: run {
                    // 2) Next unwatched episode after last watched episode
                    val lastWatched = ordered.filter { it.watched }.maxByOrNull {
                        it.seasonNumber * 10_000 + it.episodeNumber
                    }
                    if (lastWatched != null) {
                        ordered.firstOrNull { ep ->
                            !ep.watched &&
                                ep.id !in hiddenIds &&
                                (ep.seasonNumber * 10_000 + ep.episodeNumber) >
                                (lastWatched.seasonNumber * 10_000 + lastWatched.episodeNumber)
                        }
                    } else {
                        null
                    }
                }

                if (chosen != null) {
                    val sortKey = maxOf(
                        chosen.updatedAt,
                        ordered.filter { it.watched }.maxOfOrNull { it.updatedAt } ?: 0L,
                    )
                    candidates += sortKey to ContinueWatchingItem(
                        episode = chosen.toDomain(
                            files = filesByEp[chosen.id].orEmpty().map { it.toDomain() },
                        ),
                        seriesTitle = series.title,
                        backdropUrl = series.backdropUrl ?: series.posterUrl,
                    )
                }
            }

            return candidates
                .sortedByDescending { it.first }
                .take(limit)
                .map { it.second }
        }
    }

    data class WatchProgressOutcome(
        val storedPositionMs: Long,
        val watched: Boolean,
        val ignoreShortSession: Boolean,
    )
}
