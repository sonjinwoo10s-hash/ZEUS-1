package com.example.startup

import android.content.Context
import androidx.startup.Initializer
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.zeus.core.data.worker.DebridCacheSyncWorker
import com.zeus.core.data.worker.EpisodeCalendarWorker
import com.zeus.core.data.worker.RssAutomationWorker
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * App Startup initializer deferring periodic Debrid cache sync, 24h calendar refresh,
 * and 30m RSS automation onto Dispatchers.Default so cold start stays well below 1.5s.
 */
class ZeusStartupInitializer : Initializer<Unit> {

    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun create(context: Context) {
        val appContext = context.applicationContext
        initScope.launch {
            runCatching {
                val wm = WorkManager.getInstance(appContext)
                val netConstraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val syncRequest = PeriodicWorkRequestBuilder<DebridCacheSyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(netConstraints)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    "zeus_debrid_cache_sync",
                    ExistingPeriodicWorkPolicy.KEEP,
                    syncRequest,
                )

                val calendarRequest = PeriodicWorkRequestBuilder<EpisodeCalendarWorker>(24, TimeUnit.HOURS)
                    .setConstraints(netConstraints)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    "zeus_episode_calendar",
                    ExistingPeriodicWorkPolicy.KEEP,
                    calendarRequest,
                )

                val rssRequest = PeriodicWorkRequestBuilder<RssAutomationWorker>(30, TimeUnit.MINUTES)
                    .setConstraints(netConstraints)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    "zeus_rss_automation",
                    ExistingPeriodicWorkPolicy.KEEP,
                    rssRequest,
                )
            }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
