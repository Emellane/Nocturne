// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.model

import java.util.concurrent.atomic.AtomicLong

/**
 * Générateur d'identifiants légers pour les événements conservés en mémoire
 * (journaux, transferts). Évite le coût de UUID.randomUUID() sur les chemins chauds.
 */
object EventIdGenerator {
    private val sequence = AtomicLong(0L)

    fun next(): String = "evt-" + sequence.incrementAndGet().toString(36)
}
