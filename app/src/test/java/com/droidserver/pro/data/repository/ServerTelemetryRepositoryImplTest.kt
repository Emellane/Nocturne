// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.repository

import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.model.TransferDirection
import com.droidserver.pro.domain.model.TransferRecord
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServerTelemetryRepositoryImplTest {

    private fun transfer(id: String, bytes: Long) = TransferRecord(
        id = id,
        timestampMillis = 1_000L,
        protocol = ProtocolType.SFTP,
        direction = TransferDirection.UPLOAD,
        fileName = "$id.bin",
        bytesTransferred = bytes,
        durationMillis = 500L,
        clientIp = "192.168.1.10",
        success = true
    )

    private fun log(message: String) = ServerLogEntry(
        id = "log-$message",
        timestampMillis = 1_000L,
        level = LogLevel.INFO,
        protocol = ProtocolType.FTP,
        message = message
    )

    @Test
    fun `recordTransfer batches total bytes into a single runtime update per publish window`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)
        val observedTotals = mutableListOf<Long>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.runtimeState.collect { observedTotals += it.totalBytesTransferred }
        }

        repository.recordTransfer(transfer("t1", 1_000L))
        repository.recordTransfer(transfer("t2", 2_500L))
        repository.recordTransfer(transfer("t3", 500L))
        runCurrent()
        advanceTimeBy(199L)
        runCurrent()

        assertEquals(listOf(0L), observedTotals)
        assertTrue(repository.transferHistory.value.isEmpty())

        advanceTimeBy(1L)
        runCurrent()

        assertEquals(listOf(0L, 4_000L), observedTotals)
        assertEquals(listOf("t3", "t2", "t1"), repository.transferHistory.value.map { it.id })
        collector.cancel()
    }

    @Test
    fun `transfers arriving during a publish window are flushed together and next window starts fresh`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)

        repository.recordTransfer(transfer("t1", 100L))
        advanceTimeBy(100L)
        runCurrent()
        repository.recordTransfer(transfer("t2", 250L))
        advanceTimeBy(99L)
        runCurrent()
        assertEquals(0L, repository.runtimeState.value.totalBytesTransferred)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(350L, repository.runtimeState.value.totalBytesTransferred)
        assertEquals(listOf("t2", "t1"), repository.transferHistory.value.map { it.id })

        repository.recordTransfer(transfer("t3", 50L))
        advanceTimeBy(199L)
        runCurrent()
        assertEquals(350L, repository.runtimeState.value.totalBytesTransferred)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(400L, repository.runtimeState.value.totalBytesTransferred)
        assertEquals(listOf("t3", "t2", "t1"), repository.transferHistory.value.map { it.id })
    }

    @Test
    fun `logs still publish in batches after the publish interval`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)

        repository.appendLog(log("a"))
        repository.appendLog(log("b"))
        advanceTimeBy(199L)
        runCurrent()
        assertTrue(repository.serverLogs.value.isEmpty())

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(listOf("b", "a"), repository.serverLogs.value.map { it.message })
    }

    @Test
    fun `speeds scale with the real elapsed time between samples and reset after draining`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)

        repository.addActiveBytes(uploadDelta = 1_500L, downloadDelta = 250L)
        assertEquals(3_000L to 500L, repository.drainAndSampleSpeeds(elapsedMillis = 500L))
        assertEquals(0L to 0L, repository.drainAndSampleSpeeds(elapsedMillis = 1_000L))

        repository.addActiveBytes(uploadDelta = 0L, downloadDelta = 2_000L)
        assertEquals(0L to 2_000_000L, repository.drainAndSampleSpeeds(elapsedMillis = 0L))

        repository.addActiveBytes(uploadDelta = -10L, downloadDelta = 0L)
        assertEquals(0L to 0L, repository.drainAndSampleSpeeds(elapsedMillis = 1_000L))
    }

    @Test
    fun `active bytes wake the waiter immediately after an idle drain`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)

        val waiter = async { repository.awaitActivitySignal(10_000L) }
        runCurrent()
        repository.addActiveBytes(uploadDelta = 128L, downloadDelta = 0L)
        runCurrent()
        assertTrue(waiter.await())

        assertEquals(128L to 0L, repository.drainAndSampleSpeeds(elapsedMillis = 1_000L))

        val nextWaiter = async { repository.awaitActivitySignal(5_000L) }
        runCurrent()
        repository.addActiveBytes(uploadDelta = 64L, downloadDelta = 0L)
        runCurrent()
        assertTrue(nextWaiter.await())
    }

    @Test
    fun `logs and completed transfers wake the waiter`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)

        val logWaiter = async { repository.awaitActivitySignal(5_000L) }
        runCurrent()
        repository.appendLog(log("session"))
        runCurrent()
        assertTrue(logWaiter.await())

        val transferWaiter = async { repository.awaitActivitySignal(5_000L) }
        runCurrent()
        repository.recordTransfer(transfer("t1", 10L))
        runCurrent()
        assertTrue(transferWaiter.await())
    }

    @Test
    fun `waiter returns false when no activity arrives before the timeout`() = runTest {
        val repository = ServerTelemetryRepositoryImpl(backgroundScope)

        val waiter = async { repository.awaitActivitySignal(1_000L) }
        runCurrent()
        advanceTimeBy(999L)
        runCurrent()
        assertFalse(waiter.isCompleted)

        advanceTimeBy(1L)
        runCurrent()
        assertFalse(waiter.await())
    }
}
