// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

import org.junit.Assert.assertEquals
import org.junit.Test

class TelemetrySchedulerTest {

    @Test
    fun `busy server refreshes every second regardless of idle auto-stop`() {
        assertEquals(
            1_000L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = 50_000L,
                busy = true,
                lastActivityMillis = 49_000L,
                idleAutoStopMinutes = 1
            )
        )
        assertEquals(
            1_000L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = 50_000L,
                busy = true,
                lastActivityMillis = 0L,
                idleAutoStopMinutes = 0
            )
        )
    }

    @Test
    fun `idle server with auto-stop disabled waits the full idle interval`() {
        assertEquals(
            10_000L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = 500_000L,
                busy = false,
                lastActivityMillis = 0L,
                idleAutoStopMinutes = 0
            )
        )
    }

    @Test
    fun `idle wait is capped by the idle auto-stop interval`() {
        val lastActivity = 1_000_000L
        assertEquals(
            10_000L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = lastActivity + 1_000L,
                busy = false,
                lastActivityMillis = lastActivity,
                idleAutoStopMinutes = 1
            )
        )
        assertEquals(
            5_000L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = lastActivity + 55_000L,
                busy = false,
                lastActivityMillis = lastActivity,
                idleAutoStopMinutes = 1
            )
        )
        assertEquals(
            1L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = lastActivity + 60_000L,
                busy = false,
                lastActivityMillis = lastActivity,
                idleAutoStopMinutes = 1
            )
        )
        assertEquals(
            1L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = lastActivity + 120_000L,
                busy = false,
                lastActivityMillis = lastActivity,
                idleAutoStopMinutes = 1
            )
        )
    }

    @Test
    fun `idle auto-stop with a long duration still caps the wait at ten seconds`() {
        assertEquals(
            10_000L,
            TelemetryScheduler.nextDelayMillis(
                nowMillis = 0L,
                busy = false,
                lastActivityMillis = 0L,
                idleAutoStopMinutes = Int.MAX_VALUE
            )
        )
    }
}
