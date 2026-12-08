package com.zeus.core.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.zeus.core.data.db.EpisodeDao
import com.zeus.core.data.db.SeriesDao
import com.zeus.core.data.db.WatchlistDao
import com.zeus.core.domain.repository.SeriesRepository
import com.zeus.core.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class EpisodeCalendarWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val seriesRepository: SeriesRepository,
    private val seriesDao: SeriesDao,
    private val episodeDao: EpisodeDao,
    private val watchlistDao: WatchlistDao,
    private val settingsRepository: SettingsRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = settingsRepository.settings.first()
        seriesRepository.refreshWatchlistCalendar()

        if (settings.newEpisodeAlertsEnabled) {
            val now = System.currentTimeMillis()
            val windowEnd = now + 24L * 3_600_000L
            val upcoming = episodeDao.observeUpcomingBetween(now, windowEnd).first()
            val watchlist = watchlistDao.getAllOnce().associateBy { it.seriesId }
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(nm)

            upcoming.forEach { ep ->
                val wl = watchlist[ep.seriesId]
                if (wl?.notifyNewEpisodes == true) {
                    val series = seriesDao.getById(ep.seriesId)
                    val code = "S${ep.seasonNumber.toString().padStart(2, '0')}E${ep.episodeNumber.toString().padStart(2, '0')}"
                    val notif = NotificationCompat.Builder(appContext, CHANNEL_SERIES)
                        .setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setContentTitle("${series?.title ?: "Series"} • $code")
                        .setContentText(ep.title ?: "New episode airing soon")
                        .setAutoCancel(true)
                        .build()
                    nm.notify(ep.id.hashCode(), notif)
                }
            }
        }
        return Result.success()
    }

    private fun ensureChannel(nm: NotificationManager) {
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERIES,
                "ZEUS Episode Alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    companion object {
        private const val CHANNEL_SERIES = "zeus_series_alerts"
    }
}
