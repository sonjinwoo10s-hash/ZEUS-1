package com.zeus.core.data.download

import com.zeus.core.data.db.DownloadChunkDao
import com.zeus.core.data.db.DownloadChunkEntity
import com.zeus.core.data.db.TransferDao
import com.zeus.core.domain.model.TransferStatus
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

data class ChunkDownloadResult(
    val totalBytes: Long,
    val connectionsUsed: Int,
    val durationMs: Long,
    val avgSpeedBytesPerSec: Long,
    val sha256Hex: String,
)

@Singleton
class ParallelChunkDownloader @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val chunkDao: DownloadChunkDao,
    private val transferDao: TransferDao,
    private val speedTracker: DownloadSpeedTracker,
) {

    suspend fun download(
        transferId: String,
        url: String,
        targetFile: File,
        requestedConnections: Int,
        maxSimultaneousFiles: Int,
        isStopped: () -> Boolean,
        onProgressPct: suspend (pct: Int, indeterminate: Boolean) -> Unit,
    ): ChunkDownloadResult {
        val startMs = System.currentTimeMillis()
        val headInfo = probeRemoteFile(url)
        val totalBytes = headInfo.contentLength
        val supportsRange = headInfo.supportsRange && totalBytes > MIN_MULTICHUNK_BYTES

        val allowedByCap = computeAllowedConnections(
            requested = requestedConnections,
            maxFiles = maxSimultaneousFiles,
            activeSocketsNow = speedTracker.activeSocketCount(),
        )
        val effectiveChunks = if (supportsRange) allowedByCap else 1

        var chunks = chunkDao.getByTransfer(transferId)
        val existingMatchesLength = chunks.isNotEmpty() &&
            totalBytes > 0L &&
            chunks.maxOf { it.endByte } + 1L == totalBytes &&
            targetFile.exists() &&
            targetFile.length() == totalBytes

        if (!existingMatchesLength || !supportsRange) {
            chunkDao.deleteByTransfer(transferId)
            if (targetFile.exists() && !supportsRange) {
                targetFile.delete()
            }
            chunks = if (supportsRange && totalBytes > 0L) {
                buildChunkPlan(transferId, totalBytes, effectiveChunks).also {
                    chunkDao.upsertAll(it)
                }
            } else {
                listOf(
                    DownloadChunkEntity(
                        id = "${transferId}_0",
                        transferId = transferId,
                        chunkIndex = 0,
                        startByte = 0L,
                        endByte = (totalBytes - 1L).coerceAtLeast(-1L),
                        downloadedBytes = 0L,
                        completed = false,
                    ),
                ).also { chunkDao.upsertAll(it) }
            }
        }

        if (totalBytes > 0L) {
            RandomAccessFile(targetFile, "rw").use { raf ->
                if (raf.length() != totalBytes) {
                    raf.setLength(totalBytes)
                }
            }
        }

        val totalDownloaded = AtomicLong(chunks.sumOf { it.downloadedBytes })
        val adaptiveController = AdaptiveConcurrencyController(
            initialConnections = effectiveChunks,
            isDebugLog = true,
        )

        transferDao.updateProgress(
            id = transferId,
            status = TransferStatus.RUNNING.name,
            downloadedBytes = totalDownloaded.get(),
            totalBytes = totalBytes,
            speedBytesPerSec = 0L,
            localUri = null,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
        )

        try {
            coroutineScope {
                val adaptiveMonitorJob = launch(Dispatchers.Default) {
                    while (isActive) {
                        delay(AdaptiveConcurrencyController.EVAL_INTERVAL_MS)
                        val movingAvg = speedTracker.currentMovingAverageFor(transferId)
                        adaptiveController.recordSample(movingAvg)
                    }
                }

                val uiReporterJob = launch(Dispatchers.IO) {
                    while (isActive) {
                        delay(450L)
                        val snap = speedTracker.snapshot.value
                        val curSpeed = snap.perTransferCurrentBps[transferId] ?: 0L
                        val done = totalDownloaded.get()
                        val pct = if (totalBytes > 0L) {
                            ((done * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        transferDao.updateProgress(
                            id = transferId,
                            status = TransferStatus.RUNNING.name,
                            downloadedBytes = done,
                            totalBytes = totalBytes,
                            speedBytesPerSec = curSpeed,
                            localUri = null,
                            errorMessage = null,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                        onProgressPct(pct, totalBytes <= 0L)
                    }
                }

                try {
                    val incompleteChunks = chunks.filter { !it.completed }
                    incompleteChunks.map { chunk ->
                        async(Dispatchers.IO) {
                            downloadChunk(
                                transferId = transferId,
                                url = url,
                                targetFile = targetFile,
                                chunk = chunk,
                                supportsRange = supportsRange,
                                totalDownloaded = totalDownloaded,
                                isStopped = isStopped,
                            )
                        }
                    }.awaitAll()
                } finally {
                    adaptiveMonitorJob.cancel()
                    uiReporterJob.cancel()
                }
            }

            if (isStopped()) {
                throw CancellationException("Download stopped by WorkManager")
            }

            // Final size check & SHA-256 verification
            val finalSize = if (totalBytes > 0L) totalBytes else targetFile.length()
            if (totalBytes > 0L && targetFile.length() != totalBytes) {
                error("Size mismatch: expected $totalBytes bytes, got ${targetFile.length()}")
            }
            val digestHex = computeSha256(targetFile)

            chunkDao.deleteByTransfer(transferId)
            val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val avgSpeed = (finalSize * 1000L) / durationMs
            return ChunkDownloadResult(
                totalBytes = finalSize,
                connectionsUsed = adaptiveController.currentConnections.coerceAtMost(effectiveChunks),
                durationMs = durationMs,
                avgSpeedBytesPerSec = avgSpeed,
                sha256Hex = digestHex,
            )
        } finally {
            speedTracker.clearTransfer(transferId)
        }
    }

    private suspend fun downloadChunk(
        transferId: String,
        url: String,
        targetFile: File,
        chunk: DownloadChunkEntity,
        supportsRange: Boolean,
        totalDownloaded: AtomicLong,
        isStopped: () -> Boolean,
    ) {
        val currentOffset = chunk.startByte + chunk.downloadedBytes
        if (supportsRange && chunk.endByte >= chunk.startByte && currentOffset > chunk.endByte) {
            chunkDao.updateChunkProgress(chunk.id, chunk.downloadedBytes, true)
            return
        }

        val reqBuilder = Request.Builder().url(url)
        if (supportsRange && chunk.endByte >= chunk.startByte) {
            reqBuilder.header("Range", "bytes=$currentOffset-${chunk.endByte}")
        } else if (currentOffset > 0L && supportsRange) {
            reqBuilder.header("Range", "bytes=$currentOffset-")
        }

        speedTracker.incrementSockets(1)
        try {
            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 416) {
                    error("HTTP ${response.code}: ${response.message}")
                }
                if (response.code == 416) {
                    chunkDao.updateChunkProgress(chunk.id, chunk.downloadedBytes, true)
                    return
                }
                val body = response.body ?: error("Empty response body")
                val buffer = ByteArray(IO_BUFFER_SIZE)
                var chunkDone = chunk.downloadedBytes
                var writePos = chunk.startByte + chunkDone
                var lastPersistBytes = chunkDone

                RandomAccessFile(targetFile, "rw").use { raf ->
                    raf.seek(writePos)
                    body.byteStream().use { input ->
                        while (true) {
                            if (isStopped()) {
                                chunkDao.updateChunkProgress(chunk.id, chunkDone, false)
                                throw CancellationException("Stopped")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            writePos += read
                            chunkDone += read
                            totalDownloaded.addAndGet(read.toLong())
                            speedTracker.recordBytes(transferId, read.toLong())

                            if (chunkDone - lastPersistBytes >= PERSIST_CHUNK_STEP_BYTES) {
                                chunkDao.updateChunkProgress(chunk.id, chunkDone, false)
                                lastPersistBytes = chunkDone
                            }
                        }
                    }
                }
                chunkDao.updateChunkProgress(chunk.id, chunkDone, true)
            }
        } finally {
            speedTracker.incrementSockets(-1)
        }
    }

    private fun probeRemoteFile(url: String): RemoteProbe {
        runCatching {
            val headReq = Request.Builder().url(url).head().build()
            okHttpClient.newCall(headReq).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                if (len > 0L) {
                    return RemoteProbe(contentLength = len, supportsRange = acceptRanges)
                }
            }
        }
        // Fallback probe with single byte range
        return runCatching {
            val rangeReq = Request.Builder().url(url).header("Range", "bytes=0-0").build()
            okHttpClient.newCall(rangeReq).execute().use { resp ->
                if (resp.code == 206) {
                    val contentRange = resp.header("Content-Range").orEmpty()
                    val total = contentRange.substringAfter('/', "").toLongOrNull() ?: -1L
                    RemoteProbe(contentLength = total, supportsRange = total > 0L)
                } else {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    RemoteProbe(contentLength = len, supportsRange = false)
                }
            }
        }.getOrDefault(RemoteProbe(-1L, false))
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(IO_BUFFER_SIZE)
        file.inputStream().use { input ->
            while (true) {
                val r = input.read(buf)
                if (r == -1) break
                digest.update(buf, 0, r)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private data class RemoteProbe(
        val contentLength: Long,
        val supportsRange: Boolean,
    )

    companion object {
        private const val MIN_MULTICHUNK_BYTES = 1_048_576L // 1 MB threshold for multi-chunk
        private const val IO_BUFFER_SIZE = 64 * 1024
        private const val PERSIST_CHUNK_STEP_BYTES = 512L * 1024L
        const val HARD_SOCKET_CAP = 40

        fun computeAllowedConnections(
            requested: Int,
            maxFiles: Int,
            activeSocketsNow: Int,
        ): Int {
            val safeFiles = maxFiles.coerceIn(1, 5)
            val safeReq = requested.coerceIn(1, 8)
            val perFileBudget = (HARD_SOCKET_CAP / safeFiles).coerceAtMost(safeReq)
            val remainingHeadroom = (HARD_SOCKET_CAP - activeSocketsNow).coerceAtLeast(1)
            return minOf(perFileBudget, remainingHeadroom).coerceIn(1, 8)
        }

        fun buildChunkPlan(
            transferId: String,
            totalBytes: Long,
            chunkCount: Int,
        ): List<DownloadChunkEntity> {
            val n = chunkCount.coerceIn(1, 8)
            val baseSize = totalBytes / n
            val result = ArrayList<DownloadChunkEntity>(n)
            var cursor = 0L
            for (i in 0 until n) {
                val end = if (i == n - 1) totalBytes - 1L else (cursor + baseSize - 1L)
                result += DownloadChunkEntity(
                    id = "${transferId}_$i",
                    transferId = transferId,
                    chunkIndex = i,
                    startByte = cursor,
                    endByte = end,
                    downloadedBytes = 0L,
                    completed = false,
                )
                cursor = end + 1L
            }
            return result
        }
    }
}
