// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.security

import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BruteForceGuardTest {

    private val configFlow = MutableStateFlow(
        ServerConfig(maxFailedAttempts = 3, lockoutDurationSeconds = 60)
    )
    private val configRepo = mockk<ServerConfigRepository> {
        every { configFlow } returns this@BruteForceGuardTest.configFlow
    }
    private val telemetryRepo = mockk<ServerTelemetryRepository>(relaxed = true)

    @Test
    fun `blocks ip after max failed attempts and unblocks after lockout expires`() {
        val guard = BruteForceGuard(configRepo, telemetryRepo)
        val ip = "/192.168.1.42:51234"

        assertFalse(guard.isBlocked(ip, nowMillis = 1_000L))
        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 1_000L)
        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 2_000L)
        assertFalse(guard.isBlocked(ip, nowMillis = 2_500L))

        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 3_000L)
        assertTrue(guard.isBlocked(ip, nowMillis = 10_000L))
        assertFalse(guard.isBlocked(ip, nowMillis = 65_000L))

        verify(atLeast = 3) { telemetryRepo.appendLog(any()) }
    }

    @Test
    fun `resets failure count on successful login`() {
        val guard = BruteForceGuard(configRepo, telemetryRepo)
        val ip = "192.168.1.50"

        guard.recordFailure(ip, ProtocolType.FTPS, "android", nowMillis = 1_000L)
        guard.recordFailure(ip, ProtocolType.FTPS, "android", nowMillis = 2_000L)
        guard.recordSuccess(ip, ProtocolType.FTPS, "android")
        guard.recordFailure(ip, ProtocolType.FTPS, "android", nowMillis = 3_000L)

        assertFalse(guard.isBlocked(ip, nowMillis = 3_500L))
    }

    @Test
    fun `normalizes IPv4, IPv6, IPv4-mapped and zone IDs without collisions`() {
        assertEquals("192.168.1.42", BruteForceGuard.normalizeIp("/192.168.1.42:51234"))
        assertEquals("fe80::1a2b:3c4d", BruteForceGuard.normalizeIp("/[fe80::1a2b:3c4d%wlan0]:51234"))
        assertEquals("192.168.1.10", BruteForceGuard.normalizeIp("/[::ffff:192.168.1.10]:2222"))
        assertEquals("192.168.1.10", BruteForceGuard.normalizeIp("/::ffff:192.168.1.10:2222"))
        assertEquals("2001:db8::1", BruteForceGuard.normalizeIp("2001:db8::1"))

        val guard = BruteForceGuard(configRepo, telemetryRepo)
        val ipv6A = "/[fe80::1]:50001"
        val ipv6B = "/[fe80::2]:50002"
        repeat(3) { idx ->
            guard.recordFailure(ipv6A, ProtocolType.SFTP, "android", nowMillis = 1_000L + idx)
        }
        assertTrue(guard.isBlocked(ipv6A, nowMillis = 5_000L))
        assertFalse(guard.isBlocked(ipv6B, nowMillis = 5_000L))
    }

    @Test
    fun `after lockout expiry a new failure starts a fresh count`() {
        val guard = BruteForceGuard(configRepo, telemetryRepo)
        val ip = "192.168.1.77"

        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 1_000L)
        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 2_000L)
        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 3_000L)
        assertTrue(guard.isBlocked(ip, nowMillis = 10_000L))
        assertFalse(guard.isBlocked(ip, nowMillis = 64_000L))

        // L'état expiré a été purgé : deux nouveaux échecs ne suffisent pas à rebloquer.
        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 65_000L)
        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 66_000L)
        assertFalse(guard.isBlocked(ip, nowMillis = 66_500L))

        guard.recordFailure(ip, ProtocolType.SFTP, "android", nowMillis = 67_000L)
        assertTrue(guard.isBlocked(ip, nowMillis = 67_500L))
    }
}
