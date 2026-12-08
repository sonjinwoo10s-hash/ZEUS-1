package com.zeus.core.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.zeus.core.data.db.DownloadTelemetryDao
import com.zeus.core.data.db.DownloadTelemetryEntity
import com.zeus.core.data.db.TransferDao
import com.zeus.core.data.download.NetworkConnectionMonitor
import com.zeus.core.data.download.ParallelChunkDownloader
import com.zeus.core.domain.model.TransferStatus
import com.zeus.core.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class ZeusDownloadWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val parallelDownloader: ParallelChunkDownloader,
    private val transferDao: TransferDao,
    private val telemetryDao: DownloadTelemetryDao,
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkConnectionMonitor,
) : CoroutineWorker(appContext, params) {

    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val transferId = inputData.getString(KEY_TRANSFER_ID) ?: return@withContext Result.failure()
        val transfer = transferDao.getById(transferId) ?: return@withContext Result.failure()
        val settings = settingsRepository.settings.first()

        ensureChannels()

        if (networkMonitor.isDataSaverBlocking()) {
            transferDao.updateProgress(
                id = transferId,
                status = TransferStatus.PAUSED.name,
                downloadedBytes = transfer.downloadedBytes,
                totalBytes = transfer.totalBytes,
                speedBytesPerSec = 0L,
                localUri = null,
                errorMessage = "Paused by Android Data Saver",
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            return@withContext Result.retry()
        }

        if (transferDao.countRunning() >= settings.maxConcurrentDownloads &&
            transfer.status != TransferStatus.RUNNING.name
        ) {
            return@withContext Result.retry()
        }

        val notifId = transferId.hashCode().let { if (it == 0) 1001 else kotlin.math.abs(it) }
        setForeground(createForegroundInfo(notifId, transfer.title, 0, true))

        val partialDir = File(appContext.filesDir, "zeus_partial").apply { mkdirs() }
        val safeName = transfer.title.replace(Regex("""[^\w.\- ]"""), "_").ifBlank { "zeus_file" }
        val partialFile = File(partialDir, "$transferId.part")

        return@withContext try {
            val result = parallelDownloader.download(
                transferId = transferId,
                url = transfer.sourceUrl,
                targetFile = partialFile,
                requestedConnections = settings.connectionsPerFile,
                maxSimultaneousFiles = settings.maxConcurrentDownloads,
                isStopped = { isStopped },
                onProgressPct = { pct, indeterminate ->
                    setForeground(createForegroundInfo(notifId, transfer.title, pct, indeterminate))
                },
            )

            val savedUri = publishToDownloads(partialFile, safeName)
            partialFile.delete()

            val now = System.currentTimeMillis()
            transferDao.updateProgress(
                id = transferId,
                status = TransferStatus.COMPLETED.name,
                downloadedBytes = result.totalBytes,
                totalBytes = result.totalBytes,
                speedBytesPerSec = 0L,
                localUri = savedUri.toString(),
                errorMessage = null,
                updatedAtEpochMs = now,
            )

            telemetryDao.recordAndTrim(
                DownloadTelemetryEntity(
                    id = UUID.randomUUID().toString(),
                    title = transfer.title,
                    providerType = transfer.providerType,
                    fileSizeBytes = result.totalBytes,
                    avgSpeedBytesPerSec = result.avgSpeedBytesPerSec,
                    connectionsUsed = result.connectionsUsed,
                    durationMs = result.durationMs,
                    completedAtEpochMs = now,
                ),
            )

            if (settings.notificationsEnabled) {
                postCompletionNotification(notifId + 1, transfer.title, success = true, null)
            }
            Result.success()
        } catch (ce: CancellationException) {
            val current = transferDao.getById(transferId)
            transferDao.updateProgress(
                id = transferId,
                status = TransferStatus.PAUSED.name,
                downloadedBytes = current?.downloadedBytes ?: transfer.downloadedBytes,
                totalBytes = current?.totalBytes ?: transfer.totalBytes,
                speedBytesPerSec = 0L,
                localUri = null,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            throw ce
        } catch (t: Throwable) {
            val current = transferDao.getById(transferId)
            transferDao.updateProgress(
                id = transferId,
                status = TransferStatus.FAILED.name,
                downloadedBytes = current?.downloadedBytes ?: transfer.downloadedBytes,
                totalBytes = current?.totalBytes ?: transfer.totalBytes,
                speedBytesPerSec = 0L,
                localUri = null,
                errorMessage = t.message ?: "Download error",
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            if (settings.notificationsEnabled) {
                postCompletionNotification(
                    notifId + 1,
                    transfer.title,
                    success = false,
                    t.message ?: "Network error",
                )
            }
            Result.retry()
        }
    }

    private fun publishToDownloads(source: File, fileName: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/ZEUS")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return Uri.fromFile(source)
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        }
        val dir = File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "ZEUS",
        ).apply { mkdirs() }
        val dest = File(dir, fileName)
        source.copyTo(dest, overwrite = true)
        return Uri.fromFile(dest)
    }

    private fun createForegroundInfo(
        notificationId: Int,
        title: String,
        progressPct: Int,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(appContext, CHANNEL_TRANSFERS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("ZEUS • $title")
            .setContentText(if (indeterminate) "Downloading..." else "$progressPct%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPct, indeterminate)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun postCompletionNotification(
        notificationId: Int,
        title: String,
        success: Boolean,
        errorText: String?,
    ) {
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ALERTS)
            .setSmallIcon(
                if (success) {
                    android.R.drawable.stat_sys_download_done
                } else {
                    android.R.drawable.stat_notify_error
                },
            )
            .setContentTitle(if (success) "ZEUS Download Complete" else "ZEUS Download Failed")
            .setContentText(if (success) title else "$title: ${errorText.orEmpty()}")
            .setAutoCancel(true)
            .build()
        notificationManager.notify(notificationId, notification)
    }

    private fun ensureChannels() {
        val transferChannel = NotificationChannel(
            CHANNEL_TRANSFERS,
            "ZEUS Transfers",
            NotificationManager.IMPORTANCE_LOW,
        )
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "ZEUS Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        notificationManager.createNotificationChannel(transferChannel)
        notificationManager.createNotificationChannel(alertChannel)
    }

    companion object {
        const val KEY_TRANSFER_ID = "transfer_id"
        private const val CHANNEL_TRANSFERS = "zeus_transfers"
        private const val CHANNEL_ALERTS = "zeus_alerts"
    }
}
