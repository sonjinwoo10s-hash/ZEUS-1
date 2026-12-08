package com.zeus.core.data.repository

import com.zeus.core.data.db.AccountDao
import com.zeus.core.data.db.EpisodeDao
import com.zeus.core.data.db.RssSeriesRuleDao
import com.zeus.core.data.db.SeriesDao
import com.zeus.core.data.db.SeriesEntity
import com.zeus.core.data.db.TorrentDao
import com.zeus.core.data.db.WatchlistDao
import com.zeus.core.data.parser.EpisodeParser
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.ParsedEpisode
import com.zeus.core.domain.model.PreferredQuality
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.RssAutomationRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import com.zeus.core.network.rss.RssFeedParser
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class RssAutomationRepositoryImpl @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val rssFeedParser: RssFeedParser,
    private val episodeParser: EpisodeParser,
    private val settingsRepository: SettingsRepository,
    private val watchlistDao: WatchlistDao,
    private val seriesDao: SeriesDao,
    private val episodeDao: EpisodeDao,
    private val rssRuleDao: RssSeriesRuleDao,
    private val torrentDao: TorrentDao,
    private val accountDao: AccountDao,
    private val debridRepository: DebridRepository,
    private val transferRepository: TransferRepository,
) : RssAutomationRepository {

    override suspend fun runRssCheck(): Result<Int> = runCatching {
        val settings = settingsRepository.settings.first()
        val feeds = settings.rssFeeds.filter { it.isNotBlank() }
        if (feeds.isEmpty()) return@runCatching 0

        val watchlist = watchlistDao.getAllOnce()
        // SAFETY RULE: Never auto-download shows not explicitly in user's watchlist!
        if (watchlist.isEmpty()) return@runCatching 0

        val watchedSeries = watchlist.mapNotNull { w -> seriesDao.getById(w.seriesId) }
        if (watchedSeries.isEmpty()) return@runCatching 0

        val activeAccount = accountDao.getActive() ?: return@runCatching 0
        val existingTorrents = torrentDao.getAllOnce().map { it.title.lowercase() }.toSet()
        val todayCode = LocalDate.now().dayOfWeek.shortCode()

        var queuedCount = 0
        for (feedUrl in feeds) {
            val xml = withContext(Dispatchers.IO) {
                runCatching {
                    okHttpClient.newCall(Request.Builder().url(feedUrl).build()).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                    }
                }.getOrDefault("")
            }
            if (xml.isBlank()) continue

            val entries = rssFeedParser.parse(xml)
            for (entry in entries) {
                val parsed = episodeParser.parse(entry.title)
                val targetSeries = matchWatchlistSeries(parsed, watchedSeries) ?: continue

                val rule = rssRuleDao.getBySeriesId(targetSeries.id)?.let {
                    RssSeriesRule(it.seriesId, it.allowedDaysCsv, it.blockedGroupsCsv)
                } ?: RssSeriesRule(targetSeries.id)

                if (!passesRssRules(parsed, settings.preferredQuality, rule, todayCode)) {
                    continue
                }
                val sNum = parsed.season ?: continue
                val epNum = parsed.episode ?: continue

                val alreadyOwned = episodeDao.getBySeriesOnce(targetSeries.id).any {
                    it.seasonNumber == sNum && it.episodeNumber == epNum &&
                        (!it.fileId.isNullOrBlank() || it.watched)
                }
                if (alreadyOwned || entry.title.lowercase() in existingTorrents) {
                    continue
                }

                val added = debridRepository.addMagnet(
                    magnet = entry.link,
                    accountId = activeAccount.id,
                    autoDownload = false,
                ).getOrNull() ?: continue

                if (added.status == TorrentStatus.CACHED && !added.primaryDownloadLink.isNullOrBlank()) {
                    val pType = DebridProviderType.entries.firstOrNull {
                        it.name == activeAccount.providerType
                    } ?: DebridProviderType.MOCK
                    transferRepository.enqueueDownload(
                        title = entry.title,
                        sourceUrl = added.primaryDownloadLink!!,
                        providerType = pType,
                        accountId = activeAccount.id,
                        torrentId = added.id,
                        isAutoDownloaded = true,
                    )
                    queuedCount++
                }
            }
        }
        queuedCount
    }

    companion object {
        fun matchWatchlistSeries(
            parsed: ParsedEpisode,
            watchedSeries: List<SeriesEntity>,
        ): SeriesEntity? {
            val normParsed = normalizeForMatch(parsed.title)
            if (normParsed.isBlank()) return null
            return watchedSeries.firstOrNull { s ->
                val normTitle = normalizeForMatch(s.title)
                val normOrig = s.originalTitle?.let(::normalizeForMatch)
                (normTitle == normParsed || normOrig == normParsed) &&
                    (parsed.year == null || s.year == null || parsed.year == s.year)
            }
        }

        fun passesRssRules(
            parsed: ParsedEpisode,
            preferredQuality: PreferredQuality,
            rule: RssSeriesRule,
            todayCode: String,
        ): Boolean {
            // Day filter
            val allowedDays = rule.allowedDaysCsv
                .split(',')
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() }
            if (allowedDays.isNotEmpty() && todayCode.uppercase() !in allowedDays) {
                return false
            }

            // Blocked release groups
            val blockedGroups = rule.blockedGroupsCsv
                .split(',')
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() }
            val grp = parsed.releaseGroup?.trim()?.uppercase()
            if (!grp.isNullOrBlank() && grp in blockedGroups) {
                return false
            }

            // Quality filter
            if (preferredQuality != PreferredQuality.ANY && !parsed.quality.isNullOrBlank()) {
                val targetQ = preferredQuality.label.lowercase()
                val actualQ = parsed.quality!!.lowercase()
                if (!actualQ.contains(targetQ)) {
                    return false
                }
            }
            return true
        }

        private fun normalizeForMatch(s: String): String =
            s.lowercase().replace(Regex("""[^a-z0-9\p{IsArabic}]"""), "")

        private fun DayOfWeek.shortCode(): String = when (this) {
            DayOfWeek.MONDAY -> "MON"
            DayOfWeek.TUESDAY -> "TUE"
            DayOfWeek.WEDNESDAY -> "WED"
            DayOfWeek.THURSDAY -> "THU"
            DayOfWeek.FRIDAY -> "FRI"
            DayOfWeek.SATURDAY -> "SAT"
            DayOfWeek.SUNDAY -> "SUN"
        }
    }
}
