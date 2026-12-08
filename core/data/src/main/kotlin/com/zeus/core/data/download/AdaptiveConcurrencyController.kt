package com.zeus.core.data.download

import android.util.Log

/**
 * Monitors transfer throughput every 2 seconds over a 10s moving average.
 * - If speed drops >30% continuously for 10s -> reduce connections by 1 (min 2).
 * - If speed is stable and >=80% of estimated link capacity -> increase connections by 1 (max 8).
 */
class AdaptiveConcurrencyController(
    initialConnections: Int = 4,
    private val minConnections: Int = 2,
    private val maxConnections: Int = 8,
    private val isDebugLog: Boolean = true,
    private val logger: (String) -> Unit = { msg -> runCatching { Log.d(TAG, msg) } },
) {
    var currentConnections: Int = initialConnections.coerceIn(minConnections, maxConnections)
        private set

    private val movingAvgWindow = ArrayDeque<Long>(5) // 5 samples x 2s = 10s window
    private var baselineMovingAvgBps: Long = 0L
    private var linkCapacityBps: Long = 0L
    private var lowSpeedStreakMs: Long = 0L
    private var stableHighStreakMs: Long = 0L

    @Synchronized
    fun recordSample(currentSpeedBps: Long, elapsedSinceLastMs: Long = EVAL_INTERVAL_MS): Int {
        if (currentSpeedBps < 0L) return currentConnections
        if (movingAvgWindow.size >= WINDOW_SAMPLES) {
            movingAvgWindow.removeFirst()
        }
        movingAvgWindow.addLast(currentSpeedBps)

        val movingAvg = movingAvgWindow.sum() / movingAvgWindow.size
        if (movingAvg > linkCapacityBps) {
            linkCapacityBps = movingAvg
        }
        if (baselineMovingAvgBps == 0L && movingAvgWindow.size >= 3) {
            baselineMovingAvgBps = movingAvg
        }

        val stepMs = elapsedSinceLastMs.coerceAtLeast(1000L)
        val droppedOver30Pct = baselineMovingAvgBps > 0L &&
            movingAvg < (baselineMovingAvgBps * 0.70)

        if (droppedOver30Pct) {
            lowSpeedStreakMs += stepMs
            stableHighStreakMs = 0L
            if (lowSpeedStreakMs >= DROP_WINDOW_MS && currentConnections > minConnections) {
                currentConnections -= 1
                lowSpeedStreakMs = 0L
                baselineMovingAvgBps = movingAvg
                debugLog("Throughput dropped >30% for 10s -> reduced connections to $currentConnections")
            }
        } else {
            lowSpeedStreakMs = 0L
            val nearCapacity = linkCapacityBps > 0L && movingAvg >= (linkCapacityBps * 0.80)
            val spreadOk = movingAvgWindow.size >= WINDOW_SAMPLES &&
                (movingAvgWindow.max() - movingAvgWindow.min()) <= (movingAvg * 0.25)

            if (nearCapacity && spreadOk) {
                stableHighStreakMs += stepMs
                if (stableHighStreakMs >= SCALE_UP_WINDOW_MS && currentConnections < maxConnections) {
                    currentConnections += 1
                    stableHighStreakMs = 0L
                    baselineMovingAvgBps = movingAvg
                    debugLog("Throughput stable >=80% capacity -> increased connections to $currentConnections")
                }
            } else {
                stableHighStreakMs = 0L
                if (movingAvg > baselineMovingAvgBps) {
                    baselineMovingAvgBps = movingAvg
                }
            }
        }
        return currentConnections
    }

    private fun debugLog(msg: String) {
        if (isDebugLog) {
            logger(msg)
        }
    }

    companion object {
        private const val TAG = "ZeusAdaptiveDL"
        const val EVAL_INTERVAL_MS = 2_000L
        private const val WINDOW_SAMPLES = 5
        private const val DROP_WINDOW_MS = 10_000L
        private const val SCALE_UP_WINDOW_MS = 4_000L
    }
}
