package com.zeus.core.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.zeus.core.domain.repository.RssAutomationRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class RssAutomationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val rssAutomationRepository: RssAutomationRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        rssAutomationRepository.runRssCheck()
        return Result.success()
    }
}
