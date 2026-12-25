// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.repository

import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.model.ServerRuntimeState
import com.droidserver.pro.domain.model.TransferRecord
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Télémétrie en mémoire.
 *
 * Les journaux et l'historique des transferts sont stockés dans des anneaux bornés
 * (ajout O(1) au lieu d'une recopie de toute la liste à chaque événement) et publiés
 * vers l'UI au maximum toutes les [PUBLISH_INTERVAL_MS] ms pour éviter les rafales
 * d'émissions et de recompositions lors d'une activité SFTP/FTPS intense.
 */
@Singleton
class ServerTelemetryRepositoryImpl @Inject constructor() : ServerTelemetryRepository {

    private val _runtimeState = MutableStateFlow(ServerRuntimeState())
    override val runtimeState: StateFlow<ServerRuntimeState> = _runtimeState.asStateFlow()

    private val _transferHistory = MutableStateFlow<List<TransferRecord>>(emptyList())
    override val transferHistory: StateFlow<List<TransferRecord>> = _transferHistory.asStateFlow()

    private val _serverLogs = MutableStateFlow<List<ServerLogEntry>>(emptyList())
    override val serverLogs: StateFlow<List<ServerLogEntry>> = _serverLogs.asStateFlow()

    private val pendingUploadBytes = AtomicLong(0L)
    private val pendingDownloadBytes = AtomicLong(0L)

    private val ringLock = Any()
    private val transferRing = ArrayDeque<TransferRecord>(MAX_TRANSFERS)
    private val logRing = ArrayDeque<ServerLogEntry>(MAX_LOGS)
    private val transfersDirty = AtomicBoolean(false)
    private val logsDirty = AtomicBoolean(false)
    private val publishScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun updateRuntimeState(transform: (ServerRuntimeState) -> ServerRuntimeState) {
        _runtimeState.update(transform)
    }

    override fun recordTransfer(record: TransferRecord) {
        synchronized(ringLock) {
            if (transferRing.size >= MAX_TRANSFERS) transferRing.removeLast()
            transferRing.addFirst(record)
        }
        schedulePublish(transfersDirty) {
            _transferHistory.value = synchronized(ringLock) { transferRing.toList() }
        }
        _runtimeState.update { state ->
            state.copy(totalBytesTransferred = state.totalBytesTransferred + record.bytesTransferred)
        }
    }

    override fun appendLog(entry: ServerLogEntry) {
        synchronized(ringLock) {
            if (logRing.size >= MAX_LOGS) logRing.removeLast()
            logRing.addFirst(entry)
        }
        schedulePublish(logsDirty) {
            _serverLogs.value = synchronized(ringLock) { logRing.toList() }
        }
    }

    override fun clearLogs() {
        synchronized(ringLock) { logRing.clear() }
        _serverLogs.value = emptyList()
    }

    override fun clearTransfers() {
        synchronized(ringLock) { transferRing.clear() }
        _transferHistory.value = emptyList()
    }

    private fun schedulePublish(dirty: AtomicBoolean, publish: () -> Unit) {
        if (!dirty.compareAndSet(false, true)) return
        publishScope.launch {
            delay(PUBLISH_INTERVAL_MS)
            dirty.set(false)
            publish()
        }
    }

    override fun addActiveBytes(uploadDelta: Long, downloadDelta: Long) {
        if (uploadDelta > 0L) pendingUploadBytes.addAndGet(uploadDelta)
        if (downloadDelta > 0L) pendingDownloadBytes.addAndGet(downloadDelta)
    }

    fun drainAndSampleSpeeds(): Pair<Long, Long> {
        val up = pendingUploadBytes.getAndSet(0L)
        val down = pendingDownloadBytes.getAndSet(0L)
        return up to down
    }

    companion object {
        private const val MAX_LOGS = 500
        private const val MAX_TRANSFERS = 200
        private const val PUBLISH_INTERVAL_MS = 200L
    }
}
