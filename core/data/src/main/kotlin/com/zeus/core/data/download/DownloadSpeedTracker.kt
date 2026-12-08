package com.zeus.core.data.download

import com.zeus.core.domain.model.DownloadTelemetrySnapshot
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Singleton
class DownloadSpeedTracker @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val perTransferSecondAccumulator = ConcurrentHashMap<String, AtomicLong>()
    private val perTransfer10sHistory = ConcurrentHashMap<String, ArrayDeque<Long>>()
    private val perTransferCurrentBps = ConcurrentHashMap<String, Long>()
    private val perTransferMovingAvgBps = ConcurrentHashMap<String, Long>()

    private val sparklineRing = ArrayDeque<Long>(MAX_SPARKLINE_POINTS)
    private val sessionDownloaded = AtomicLong(0L)
    private val activeSockets = AtomicInteger(0)

    @Volatile
    private var networkPaused: Boolean = false

    @Volatile
    private var dataSaverActive: Boolean = false

    @Volatile
    private var lastEmitTimeMs: Long = 0L

    private val _snapshot = MutableStateFlow(DownloadTelemetrySnapshot())
    val snapshot: StateFlow<DownloadTelemetrySnapshot> = _snapshot.asStateFlow()

    init {
        scope.launch {
            while (isActive) {
                delay(SAMPLE_INTERVAL_MS)
                sampleOneSecondWindow()
            }
        }
    }

    fun recordBytes(transferId: String, bytesCount: Long) {
        if (bytesCount <= 0L) return
        sessionDownloaded.addAndGet(bytesCount)
        perTransferSecondAccumulator
            .computeIfAbsent(transferId) { AtomicLong(0L) }
            .addAndGet(bytesCount)
        emitThrottled()
    }

    fun incrementSockets(delta: Int) {
        val next = (activeSockets.addAndGet(delta)).coerceAtLeast(0)
        activeSockets.set(next)
        emitThrottled(force = true)
    }

    fun clearTransfer(transferId: String) {
        perTransferSecondAccumulator.remove(transferId)
        perTransfer10sHistory.remove(transferId)
        perTransferCurrentBps.remove(transferId)
        perTransferMovingAvgBps.remove(transferId)
        emitThrottled(force = true)
    }

    fun setNetworkState(isNetworkPaused: Boolean, isDataSaverActive: Boolean) {
        this.networkPaused = isNetworkPaused
        this.dataSaverActive = isDataSaverActive
        emitThrottled(force = true)
    }

    fun currentMovingAverageFor(transferId: String): Long =
        perTransferMovingAvgBps[transferId] ?: 0L

    fun activeSocketCount(): Int = activeSockets.get()

    internal fun sampleOneSecondWindow() {
        var totalBps = 0L
        val activeIds = (perTransferSecondAccumulator.keys + perTransfer10sHistory.keys).toSet()
        for (id in activeIds) {
            val bytesThisSec = perTransferSecondAccumulator[id]?.getAndSet(0L) ?: 0L
            perTransferCurrentBps[id] = bytesThisSec
            val ring = perTransfer10sHistory.computeIfAbsent(id) { ArrayDeque(10) }
            if (ring.size >= 10) ring.removeFirst()
            ring.addLast(bytesThisSec)
            val avg = if (ring.isNotEmpty()) ring.sum() / ring.size else 0L
            perTransferMovingAvgBps[id] = avg
            totalBps += bytesThisSec
        }
        synchronized(sparklineRing) {
            if (sparklineRing.size >= MAX_SPARKLINE_POINTS) {
                sparklineRing.removeFirst()
            }
            sparklineRing.addLast(totalBps)
        }
        emitThrottled(force = true)
    }

    private fun emitThrottled(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastEmitTimeMs < MIN_EMIT_INTERVAL_MS) {
            return
        }
        lastEmitTimeMs = now
        val currentMap = perTransferCurrentBps.toMap()
        val avgMap = perTransferMovingAvgBps.toMap()
        val spark = synchronized(sparklineRing) { sparklineRing.toList() }
        val total = currentMap.values.sum()
        _snapshot.value = DownloadTelemetrySnapshot(
            totalSpeedBps = total,
            sessionDownloadedBytes = sessionDownloaded.get(),
            perTransferCurrentBps = currentMap,
            perTransferMovingAvgBps = avgMap,
            sparklineBps = spark,
            activeSocketCount = activeSockets.get(),
            isNetworkPaused = networkPaused,
            isDataSaverActive = dataSaverActive,
        )
    }

    companion object {
        private const val SAMPLE_INTERVAL_MS = 1000L
        private const val MIN_EMIT_INTERVAL_MS = 100L // 10 Hz max StateFlow update rate
        private const val MAX_SPARKLINE_POINTS = 60
    }
}
