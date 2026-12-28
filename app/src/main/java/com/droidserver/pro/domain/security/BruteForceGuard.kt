// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.security

import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.model.EventIdGenerator
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Protection contre les attaques par force brute et les connexions abusives.
 * Suit les tentatives échouées par adresse IP cliente et bloque temporairement
 * l'IP lorsque le seuil configuré est dépassé.
 */
@Singleton
class BruteForceGuard @Inject constructor(
    private val configRepository: ServerConfigRepository,
    private val telemetryRepository: ServerTelemetryRepository
) {
    private data class AttemptState(
        val failedCount: Int,
        val lastFailureMillis: Long,
        val lockedUntilMillis: Long
    )

    private val attemptsByIp = ConcurrentHashMap<String, AttemptState>()

    fun isBlocked(clientIp: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val normalizedIp = normalizeIp(clientIp)
        val state = attemptsByIp[normalizedIp] ?: return false
        if (state.lockedUntilMillis > nowMillis) {
            return true
        }
        if (state.lockedUntilMillis in 1..nowMillis) {
            // Suppression conditionnelle : ne pas effacer un échec enregistré concurremment.
            attemptsByIp.remove(normalizedIp, state)
        }
        return false
    }

    fun recordFailure(
        clientIp: String,
        protocol: ProtocolType,
        username: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val normalizedIp = normalizeIp(clientIp)
        val config = configRepository.configFlow.value
        val maxAttempts = config.maxFailedAttempts.coerceAtLeast(1)
        val lockoutMillis = config.lockoutDurationSeconds.coerceAtLeast(10) * 1000L

        val updated = attemptsByIp.compute(normalizedIp) { _, prev ->
            val currentCount = if (prev == null || nowMillis - prev.lastFailureMillis > lockoutMillis) {
                1
            } else {
                prev.failedCount + 1
            }
            val lockUntil = if (currentCount >= maxAttempts) {
                nowMillis + lockoutMillis
            } else {
                0L
            }
            AttemptState(
                failedCount = currentCount,
                lastFailureMillis = nowMillis,
                lockedUntilMillis = lockUntil
            )
        }!!

        val level = if (updated.lockedUntilMillis > nowMillis) LogLevel.SECURITY else LogLevel.WARN
        val msg = if (updated.lockedUntilMillis > nowMillis) {
            "IP $normalizedIp bloquée pour ${config.lockoutDurationSeconds}s après ${updated.failedCount} échecs (utilisateur='$username')"
        } else {
            "Échec d'authentification (${updated.failedCount}/$maxAttempts) pour '$username' depuis $normalizedIp"
        }

        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = nowMillis,
                level = level,
                protocol = protocol,
                message = msg,
                clientIp = normalizedIp
            )
        )
    }

    fun recordSuccess(clientIp: String, protocol: ProtocolType, username: String) {
        val normalizedIp = normalizeIp(clientIp)
        attemptsByIp.remove(normalizedIp)
        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.INFO,
                protocol = protocol,
                message = "Session authentifiée pour '$username' depuis $normalizedIp",
                clientIp = normalizedIp
            )
        )
    }

    fun resetAll() {
        attemptsByIp.clear()
    }

    companion object {
        fun normalizeIp(raw: String): String {
            val cleaned = raw.trim().removePrefix("/")
            if (cleaned.isEmpty()) return "inconnu"

            val host = when {
                cleaned.startsWith("[") -> cleaned.substringAfter("[").substringBefore("]")
                cleaned.count { it == ':' } == 1 -> cleaned.substringBefore(":")
                cleaned.startsWith("::ffff:", ignoreCase = true) -> {
                    val v4AndPort = cleaned.substring(7)
                    if (v4AndPort.count { it == ':' } == 1) v4AndPort.substringBefore(":") else v4AndPort
                }
                else -> {
                    // Adresse IPv6 sans crochets (ex : "2001:db8::1" ou "2001:db8::1:51234" si port collé)
                    val lastColon = cleaned.lastIndexOf(':')
                    val tail = if (lastColon > 0) cleaned.substring(lastColon + 1) else ""
                    val colonCount = cleaned.count { it == ':' }
                    if (colonCount > 7 && tail.all(Char::isDigit)) {
                        cleaned.substring(0, lastColon)
                    } else {
                        cleaned
                    }
                }
            }

            return host
                .substringBefore("%")
                .removePrefix("::ffff:")
                .removePrefix("::FFFF:")
                .lowercase()
                .ifBlank { "inconnu" }
        }
    }
}
