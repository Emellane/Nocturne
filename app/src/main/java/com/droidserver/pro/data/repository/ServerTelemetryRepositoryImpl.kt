package com.droidserver.pro.data.repository

import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.model.ServerRuntimeState
import com.droidserver.pro.domain.model.TransferRecord
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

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

    override fun updateRuntimeState(transform: (ServerRuntimeState) -> ServerRuntimeState) {
        _runtimeState.update(transform)
    }

    override fun recordTransfer(record: TransferRecord) {
        _transferHistory.update { list ->
            val keep = minOf(list.size, 199)
            ArrayList<TransferRecord>(keep + 1).apply {
                add(record)
                for (i in 0 until keep) add(list[i])
            }
        }
        _runtimeState.update { state ->
            state.copy(totalBytesTransferred = state.totalBytesTransferred + record.bytesTransferred)
        }
    }

    override fun appendLog(entry: ServerLogEntry) {
        _serverLogs.update { list ->
            val keep = minOf(list.size, 499)
            ArrayList<ServerLogEntry>(keep + 1).apply {
                add(entry)
                for (i in 0 until keep) add(list[i])
            }
        }
    }

    override fun clearLogs() {
        _serverLogs.value = emptyList()
    }

    override fun clearTransfers() {
        _transferHistory.value = emptyList()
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
}
