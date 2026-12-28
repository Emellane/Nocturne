// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import com.droidserver.pro.R
import com.droidserver.pro.data.ftp.FtpEnginesManager
import com.droidserver.pro.data.network.LocalNetworkMonitor
import com.droidserver.pro.data.network.MdnsServiceAdvertiser
import com.droidserver.pro.data.repository.ServerTelemetryRepositoryImpl
import com.droidserver.pro.data.sftp.SftpServerEngine
import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ProtocolRuntimeInfo
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.model.ServerRuntimeState
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.presentation.MainActivity
import com.droidserver.pro.domain.model.EventIdGenerator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Service au premier plan (ForegroundService dataSync) maintenant les serveurs
 * SFTP, FTPS et FTP actifs lorsque l'application passe en arrière-plan.
 *
 * Intègre :
 * - Maintien CPU optionnel (WakeLock partiel, sans WifiLock basse latence).
 * - Annonce mDNS / Bonjour automatique via NsdManager.
 * - Boucle de télémétrie adaptative (1 s en activité, jusqu'à 10 s au repos, réveil
 *   immédiat sur signal d'activité) et minuteur d'arrêt automatique après inactivité.
 * - Synchronisation automatique avec la tuile Paramètres Rapides Android.
 */
@AndroidEntryPoint
class FileServerForegroundService : Service() {

    @Inject lateinit var configRepository: ServerConfigRepository
    @Inject lateinit var telemetryRepository: ServerTelemetryRepositoryImpl
    @Inject lateinit var sftpEngine: SftpServerEngine
    @Inject lateinit var ftpEnginesManager: FtpEnginesManager
    @Inject lateinit var networkMonitor: LocalNetworkMonitor
    @Inject lateinit var mdnsAdvertiser: MdnsServiceAdvertiser

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var telemetryJob: Job? = null
    private val lifecycleLock = Any()
    private var startJob: Job? = null
    private var stopJob: Job? = null
    @Volatile
    private var generation = 0L
    private val performanceLocks by lazy {
        ServerPerformanceLocks(getSystemService(Context.POWER_SERVICE) as? PowerManager)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServersAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val status = telemetryRepository.runtimeState.value.status
                when (status) {
                    ServerLifecycleStatus.STARTING, ServerLifecycleStatus.RUNNING -> {
                        // Démarrage déjà en cours ou serveurs actifs : ne pas relancer une
                        // seconde séquence qui écraserait l'état ou redémarrerait les moteurs.
                        startForegroundWithNotification("Nocturne actif")
                        return START_STICKY
                    }
                    ServerLifecycleStatus.STOPPING -> {
                        // Un arrêt est en cours : ne pas inverser la transition.
                        startForegroundWithNotification("Arrêt des serveurs...")
                        return START_STICKY
                    }
                    ServerLifecycleStatus.STOPPED, ServerLifecycleStatus.ERROR -> Unit
                }
                startForegroundWithNotification("Démarrage des serveurs...")
                synchronized(lifecycleLock) {
                    val gen = ++generation
                    stopJob?.cancel()
                    stopJob = null
                    startJob?.cancel()
                    startJob = serviceScope.launch { startAllConfiguredEngines(gen) }
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithNotification(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun publishRuntimeState(
        gen: Long,
        transform: (ServerRuntimeState) -> ServerRuntimeState
    ): Boolean = synchronized(lifecycleLock) {
        if (gen != generation) return false
        telemetryRepository.updateRuntimeState(transform)
        true
    }

    private inline fun <T> withCurrentGeneration(gen: Long, block: () -> T): T? =
        synchronized(lifecycleLock) {
            if (gen != generation) null else block()
        }

    private suspend fun startAllConfiguredEngines(gen: Long) {
        val cfg = configRepository.configFlow.value
        val localIp = networkMonitor.getLocalIpv4Address()

        if (!publishRuntimeState(gen) {
                it.copy(
                    status = ServerLifecycleStatus.STARTING,
                    localIpAddress = localIp,
                    lastError = null
                )
            }
        ) return
        requestQuickTileRefresh()

        if (cfg.keepAwakeDuringTransfers) {
            if (withCurrentGeneration(gen) { acquirePerformanceLocks() } == null) return
        } else {
            if (withCurrentGeneration(gen) { releasePerformanceLocks() } == null) return
        }

        var sftpInfo = ProtocolRuntimeInfo(ProtocolType.SFTP, false, cfg.sftpPort)
        var ftpsInfo = ProtocolRuntimeInfo(ProtocolType.FTPS, false, cfg.ftpsPort)
        var ftpInfo = ProtocolRuntimeInfo(ProtocolType.FTP, false, cfg.ftpPort)
        val errors = mutableListOf<String>()

        if (cfg.sftpEnabled) {
            val started = withCurrentGeneration(gen) {
                runCatching { sftpEngine.start(cfg.sftpPort) }
            } ?: return
            started
                .onSuccess {
                    sftpInfo = ProtocolRuntimeInfo(ProtocolType.SFTP, true, cfg.sftpPort)
                }
                .onFailure { e ->
                    val msg = "SFTP (${cfg.sftpPort}) : ${formatStartupError(e)}"
                    errors.add(msg)
                    sftpInfo = ProtocolRuntimeInfo(ProtocolType.SFTP, false, cfg.sftpPort, msg)
                    logEntry(LogLevel.ERROR, ProtocolType.SFTP, msg)
                }
        }

        if (cfg.ftpsEnabled) {
            val started = withCurrentGeneration(gen) {
                runCatching { ftpEnginesManager.startFtps(cfg.ftpsPort, localIp) }
            } ?: return
            started
                .onSuccess {
                    ftpsInfo = ProtocolRuntimeInfo(ProtocolType.FTPS, true, cfg.ftpsPort)
                }
                .onFailure { e ->
                    val msg = "FTPS (${cfg.ftpsPort}) : ${formatStartupError(e)}"
                    errors.add(msg)
                    ftpsInfo = ProtocolRuntimeInfo(ProtocolType.FTPS, false, cfg.ftpsPort, msg)
                    logEntry(LogLevel.ERROR, ProtocolType.FTPS, msg)
                }
        }

        if (cfg.ftpEnabled) {
            val started = withCurrentGeneration(gen) {
                runCatching { ftpEnginesManager.startFtp(cfg.ftpPort, localIp) }
            } ?: return
            started
                .onSuccess {
                    ftpInfo = ProtocolRuntimeInfo(ProtocolType.FTP, true, cfg.ftpPort)
                }
                .onFailure { e ->
                    val msg = "FTP (${cfg.ftpPort}) : ${formatStartupError(e)}"
                    errors.add(msg)
                    ftpInfo = ProtocolRuntimeInfo(ProtocolType.FTP, false, cfg.ftpPort, msg)
                    logEntry(LogLevel.ERROR, ProtocolType.FTP, msg)
                }
        }

        val anyRunning = sftpInfo.active || ftpsInfo.active || ftpInfo.active
        if (!anyRunning) {
            if (publishRuntimeState(gen) {
                    it.copy(
                        status = ServerLifecycleStatus.ERROR,
                        localIpAddress = localIp,
                        sftpStatus = sftpInfo,
                        ftpsStatus = ftpsInfo,
                        ftpStatus = ftpInfo,
                        lastError = errors.joinToString(" | ").ifBlank { "Aucun serveur n'a pu démarrer." }
                    )
                }
            ) {
                withCurrentGeneration(gen) {
                    releasePerformanceLocks()
                    mdnsAdvertiser.unregisterAll()
                    requestQuickTileRefresh()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            return
        }

        if (cfg.mdnsDiscoveryEnabled) {
            val registered = withCurrentGeneration(gen) {
                mdnsAdvertiser.registerServices(
                    sftpPort = if (sftpInfo.active) cfg.sftpPort else null,
                    ftpsPort = if (ftpsInfo.active) cfg.ftpsPort else null,
                    ftpPort = if (ftpInfo.active) cfg.ftpPort else null
                )
            }
            if (registered == null) return
        } else {
            if (withCurrentGeneration(gen) { mdnsAdvertiser.unregisterAll() } == null) return
        }

        if (!publishRuntimeState(gen) {
                it.copy(
                    status = ServerLifecycleStatus.RUNNING,
                    localIpAddress = localIp,
                    sftpStatus = sftpInfo,
                    ftpsStatus = ftpsInfo,
                    ftpStatus = ftpInfo,
                    lastError = if (errors.isNotEmpty()) errors.joinToString(" | ") else null,
                    startedAtMillis = System.currentTimeMillis()
                )
            }
        ) return
        requestQuickTileRefresh()

        val summary = buildString {
            append(localIp)
            if (sftpInfo.active) append(" · SFTP:${cfg.sftpPort}")
            if (ftpsInfo.active) append(" · FTPS:${cfg.ftpsPort}")
            if (ftpInfo.active) append(" · FTP:${cfg.ftpPort}")
        }
        if (withCurrentGeneration(gen) { updateNotification(summary) } == null) return
        startTelemetryLoop(gen)
    }

    private fun startTelemetryLoop(gen: Long) {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            val startedElapsedMillis = SystemClock.elapsedRealtime()
            var lastActivityMillis = System.currentTimeMillis()
            var lastSampleElapsedMillis = startedElapsedMillis - TelemetryScheduler.ACTIVE_INTERVAL_MS
            var lastIpRefreshElapsedMillis = startedElapsedMillis
            var cachedIp = networkMonitor.getLocalIpv4Address()
            while (isActive && gen == generation) {
                val nowElapsedMillis = SystemClock.elapsedRealtime()
                val elapsedMillis = nowElapsedMillis - lastSampleElapsedMillis
                lastSampleElapsedMillis = nowElapsedMillis
                val (upBps, downBps) = telemetryRepository.drainAndSampleSpeeds(elapsedMillis)
                val activeConn = sftpEngine.activeSessions + ftpEnginesManager.activeSessions
                if (nowElapsedMillis - lastIpRefreshElapsedMillis >= IP_REFRESH_INTERVAL_MS) {
                    cachedIp = networkMonitor.getLocalIpv4Address()
                    lastIpRefreshElapsedMillis = nowElapsedMillis
                }
                val ip = cachedIp

                val now = System.currentTimeMillis()
                val busy = activeConn > 0 || upBps > 0L || downBps > 0L
                if (busy) {
                    lastActivityMillis = now
                }

                telemetryRepository.updateRuntimeState { state ->
                    state.copy(
                        localIpAddress = ip,
                        activeConnections = activeConn,
                        uploadBytesPerSecond = upBps,
                        downloadBytesPerSecond = downBps
                    )
                }

                // Arrêt automatique après inactivité configurée
                val idleMinutes = configRepository.configFlow.value.idleAutoStopMinutes
                if (idleMinutes > 0 && activeConn == 0) {
                    val idleLimitMs = idleMinutes * 60_000L
                    if (now - lastActivityMillis >= idleLimitMs) {
                        logEntry(
                            LogLevel.INFO,
                            null,
                            "Arrêt automatique après $idleMinutes min sans connexion active."
                        )
                        stopServersAndSelf()
                        break
                    }
                }

                // Attente adaptative, réveillée immédiatement par toute activité réseau
                val delayMillis = TelemetryScheduler.nextDelayMillis(
                    nowMillis = now,
                    busy = busy,
                    lastActivityMillis = lastActivityMillis,
                    idleAutoStopMinutes = idleMinutes
                )
                telemetryRepository.awaitActivitySignal(delayMillis)
            }
        }
    }

    private fun stopServersAndSelf() {
        synchronized(lifecycleLock) {
            val gen = ++generation
            startJob?.cancel()
            startJob = null
            telemetryJob?.cancel()
            telemetryJob = null
            stopJob?.cancel()
            telemetryRepository.updateRuntimeState {
                it.copy(status = ServerLifecycleStatus.STOPPING)
            }
            stopJob = serviceScope.launch { performStop(gen) }
        }
    }

    private fun performStop(gen: Long) {
        runCatching { mdnsAdvertiser.unregisterAll() }
        val applied = synchronized(lifecycleLock) {
            if (gen != generation) return@synchronized false
            runCatching { sftpEngine.stop() }
            runCatching { ftpEnginesManager.stopAll() }
            releasePerformanceLocks()
            telemetryRepository.updateRuntimeState { state ->
                state.copy(
                    status = ServerLifecycleStatus.STOPPED,
                    activeConnections = 0,
                    uploadBytesPerSecond = 0L,
                    downloadBytesPerSecond = 0L,
                    sftpStatus = state.sftpStatus.copy(active = false),
                    ftpsStatus = state.ftpsStatus.copy(active = false),
                    ftpStatus = state.ftpStatus.copy(active = false),
                    startedAtMillis = null
                )
            }
            true
        }
        if (!applied) return
        requestQuickTileRefresh()
        synchronized(lifecycleLock) {
            // Un nouveau démarrage a pu être demandé après l'arrêt : ne pas tuer le service.
            if (gen != generation) return
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
    }

    override fun onDestroy() {
        synchronized(lifecycleLock) {
            generation++
            startJob?.cancel()
            startJob = null
            stopJob?.cancel()
            stopJob = null
            telemetryJob?.cancel()
            telemetryJob = null
            runCatching { mdnsAdvertiser.unregisterAll() }
            runCatching { sftpEngine.stop() }
            runCatching { ftpEnginesManager.stopAll() }
            releasePerformanceLocks()
            val status = telemetryRepository.runtimeState.value.status
            if (status == ServerLifecycleStatus.STARTING ||
                status == ServerLifecycleStatus.RUNNING ||
                status == ServerLifecycleStatus.STOPPING
            ) {
                telemetryRepository.updateRuntimeState { state ->
                    state.copy(
                        status = ServerLifecycleStatus.STOPPED,
                        activeConnections = 0,
                        uploadBytesPerSecond = 0L,
                        downloadBytesPerSecond = 0L,
                        sftpStatus = state.sftpStatus.copy(active = false),
                        ftpsStatus = state.ftpsStatus.copy(active = false),
                        ftpStatus = state.ftpStatus.copy(active = false),
                        startedAtMillis = null
                    )
                }
            }
        }
        requestQuickTileRefresh()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquirePerformanceLocks() {
        performanceLocks.acquire()
    }

    private fun releasePerformanceLocks() {
        performanceLocks.release()
    }

    private fun requestQuickTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, DroidServerQuickTileService::class.java)
            )
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FileServerForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Nocturne actif")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_stop_server),
                stopIntent
            )
            .build()
    }

    private fun formatStartupError(e: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = e
        var depth = 0
        while (current != null && depth < 4) {
            val label = buildString {
                append(current.javaClass.simpleName)
                val msg = current.message?.trim()
                if (!msg.isNullOrBlank()) {
                    append(": ")
                    append(msg)
                }
            }
            if (parts.lastOrNull() != label) {
                parts.add(label)
            }
            current = current.cause
            depth++
        }
        return parts.joinToString(" → ").ifBlank { e.javaClass.simpleName }
    }

    private fun logEntry(level: LogLevel, protocol: ProtocolType?, message: String) {
        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = System.currentTimeMillis(),
                level = level,
                protocol = protocol,
                message = message
            )
        )
    }

    companion object {
        const val CHANNEL_ID = "droidserver_pro_service"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.droidserver.pro.action.START"
        const val ACTION_STOP = "com.droidserver.pro.action.STOP"
        private const val IP_REFRESH_INTERVAL_MS = 10_000L
    }
}
