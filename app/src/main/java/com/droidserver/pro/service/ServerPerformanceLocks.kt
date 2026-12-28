// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

import android.os.PowerManager

/**
 * Maintient le CPU éveillé pendant l'exécution des serveurs.
 *
 * Seul un [PowerManager.PARTIAL_WAKE_LOCK] est acquis : il garde le CPU et la pile
 * réseau actifs écran éteint sans forcer le Wi-Fi en faible latence. L'ancien
 * `WIFI_MODE_FULL_LOW_LATENCY` n'est actif que lorsque l'écran est allumé et
 * l'application au premier plan, tout en consommant davantage de batterie ; il a été retiré.
 */
internal class ServerPerformanceLocks(
    private val powerManager: PowerManager?
) {
    private var wakeLock: PowerManager.WakeLock? = null

    val isHeld: Boolean
        get() = wakeLock?.isHeld == true

    fun acquire() {
        if (isHeld) return
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            WAKE_LOCK_TAG
        )?.apply {
            setReferenceCounted(false)
            // Timeout de sécurité de 4 heures pour éviter un maintien infini
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    fun release() {
        val lock = wakeLock ?: return
        wakeLock = null
        runCatching {
            if (lock.isHeld) lock.release()
        }
    }

    companion object {
        const val WAKE_LOCK_TAG = "DroidServerPro::ServerLock"
        const val WAKE_LOCK_TIMEOUT_MS = 4 * 60 * 60 * 1000L
    }
}
