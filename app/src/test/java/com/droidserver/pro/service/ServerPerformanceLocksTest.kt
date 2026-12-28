// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

import android.os.PowerManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerPerformanceLocksTest {

    private val wakeLock = mockk<PowerManager.WakeLock>(relaxed = true)
    private val powerManager = mockk<PowerManager> {
        every {
            newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, ServerPerformanceLocks.WAKE_LOCK_TAG)
        } returns wakeLock
    }

    @Test
    fun `acquire creates one partial wake lock with safety timeout and is idempotent`() {
        every { wakeLock.isHeld } returns true
        val locks = ServerPerformanceLocks(powerManager)

        assertFalse(locks.isHeld)
        locks.acquire()
        locks.acquire()

        assertTrue(locks.isHeld)
        verify(exactly = 1) {
            powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                ServerPerformanceLocks.WAKE_LOCK_TAG
            )
        }
        verify(exactly = 1) { wakeLock.setReferenceCounted(false) }
        verify(exactly = 1) { wakeLock.acquire(ServerPerformanceLocks.WAKE_LOCK_TIMEOUT_MS) }
    }

    @Test
    fun `release releases a held lock once and clears it`() {
        every { wakeLock.isHeld } returns true
        val locks = ServerPerformanceLocks(powerManager)
        locks.acquire()

        locks.release()
        locks.release()

        assertFalse(locks.isHeld)
        verify(exactly = 1) { wakeLock.release() }
    }

    @Test
    fun `release does not touch a lock that is no longer held`() {
        every { wakeLock.isHeld } returns true
        val locks = ServerPerformanceLocks(powerManager)
        locks.acquire()

        every { wakeLock.isHeld } returns false
        locks.release()

        verify(exactly = 0) { wakeLock.release() }
    }

    @Test
    fun `missing power manager is tolerated`() {
        val locks = ServerPerformanceLocks(null)

        locks.acquire()
        assertFalse(locks.isHeld)
        locks.release()
        assertFalse(locks.isHeld)
    }
}
