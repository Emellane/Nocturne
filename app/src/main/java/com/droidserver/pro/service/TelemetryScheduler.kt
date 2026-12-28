// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

/**
 * Cadence adaptative de la boucle de télémétrie.
 *
 * - Mode actif (connexion ou transfert en cours) : rafraîchissement à 1 s.
 * - Mode inactif : réveil espacé jusqu'à [IDLE_INTERVAL_MS], sans jamais dépasser
 *   l'échéance d'arrêt automatique pour inactivité.
 */
internal object TelemetryScheduler {
    const val ACTIVE_INTERVAL_MS = 1_000L
    const val IDLE_INTERVAL_MS = 10_000L

    fun nextDelayMillis(
        nowMillis: Long,
        busy: Boolean,
        lastActivityMillis: Long,
        idleAutoStopMinutes: Int
    ): Long {
        if (busy) return ACTIVE_INTERVAL_MS
        if (idleAutoStopMinutes <= 0) return IDLE_INTERVAL_MS
        val idleLimitMs = idleAutoStopMinutes * 60_000L
        val remainingMs = lastActivityMillis + idleLimitMs - nowMillis
        return remainingMs.coerceIn(1L, IDLE_INTERVAL_MS)
    }
}
