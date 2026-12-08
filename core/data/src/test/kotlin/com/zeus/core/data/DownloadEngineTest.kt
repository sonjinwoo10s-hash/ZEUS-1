package com.zeus.core.data

import com.zeus.core.data.download.AdaptiveConcurrencyController
import com.zeus.core.data.download.DownloadSpeedTracker
import com.zeus.core.data.download.ParallelChunkDownloader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DownloadEngineTest {

    @Test
    fun `adaptive controller reduces connections by 1 when speed drops over 30pct for 10s`() {
        val logs = mutableListOf<String>()
        val controller = AdaptiveConcurrencyController(
            initialConnections = 4,
            minConnections = 2,
            maxConnections = 8,
            isDebugLog = true,
            logger = { logs += it },
        )

        // Establish baseline 10 MB/s
        repeat(5) {
            controller.recordSample(10_000_000L, elapsedSinceLastMs = 2_000L)
        }
        assertEquals(4, controller.currentConnections)

        // Drop below 70% (to 2 MB/s) across >10s of 2s samples so moving avg drops >30%
        repeat(8) {
            controller.recordSample(2_000_000L, elapsedSinceLastMs = 2_000L)
        }

        assertEquals(3, controller.currentConnections)
        assertTrue(logs.any { it.contains("reduced connections") })

        // Sustained low throughput reduces to floor = 2, never below 2
        repeat(20) {
            controller.recordSample(1_000_000L, elapsedSinceLastMs = 2_000L)
        }
        assertEquals(2, controller.currentConnections)
    }

    @Test
    fun `adaptive controller increases connections up to 8 when stable at high capacity`() {
        val logs = mutableListOf<String>()
        val controller = AdaptiveConcurrencyController(
            initialConnections = 4,
            minConnections = 2,
            maxConnections = 8,
            isDebugLog = true,
            logger = { logs += it },
        )

        repeat(6) {
            controller.recordSample(10_000_000L, elapsedSinceLastMs = 2_000L)
        }
        assertTrue(controller.currentConnections >= 5)
        assertTrue(logs.any { it.contains("increased connections") })

        repeat(30) {
            controller.recordSample(10_000_000L, elapsedSinceLastMs = 2_000L)
        }
        assertEquals(8, controller.currentConnections)
    }

    @Test
    fun `speed tracker computes 1s speed, 10s moving average, and 60s sparkline`() {
        val tracker = DownloadSpeedTracker()

        tracker.recordBytes("t1", 2_000_000L)
        tracker.sampleOneSecondWindow()

        tracker.recordBytes("t1", 4_000_000L)
        tracker.sampleOneSecondWindow()

        val snap = tracker.snapshot.value
        assertEquals(4_000_000L, snap.perTransferCurrentBps["t1"])
        assertEquals(3_000_000L, snap.perTransferMovingAvgBps["t1"])
        assertEquals(6_000_000L, snap.sessionDownloadedBytes)
        assertEquals(listOf(2_000_000L, 4_000_000L), snap.sparklineBps)
    }

    @Test
    fun `parallel chunk downloader enforces hard cap of 40 total sockets`() {
        // 5 max files * 8 connections = 40
        assertEquals(8, ParallelChunkDownloader.computeAllowedConnections(requested = 8, maxFiles = 5, activeSocketsNow = 0))
        // If 38 sockets are already active, remaining headroom is 2
        assertEquals(2, ParallelChunkDownloader.computeAllowedConnections(requested = 8, maxFiles = 2, activeSocketsNow = 38))
        // Never drops below 1
        assertEquals(1, ParallelChunkDownloader.computeAllowedConnections(requested = 4, maxFiles = 5, activeSocketsNow = 40))
    }

    @Test
    fun `buildChunkPlan produces contiguous non-overlapping ranges covering exact byte length`() {
        val total = 10_000_003L
        val chunks = ParallelChunkDownloader.buildChunkPlan("tr_1", total, chunkCount = 4)
        assertEquals(4, chunks.size)
        assertEquals(0L, chunks.first().startByte)
        assertEquals(total - 1L, chunks.last().endByte)

        for (i in 0 until chunks.size - 1) {
            assertEquals(chunks[i].endByte + 1L, chunks[i + 1].startByte)
        }
        val coveredBytes = chunks.sumOf { (it.endByte - it.startByte) + 1L }
        assertEquals(total, coveredBytes)
    }
}
