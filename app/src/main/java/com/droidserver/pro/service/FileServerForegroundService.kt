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
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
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
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.presentation.MainActivity
import com.droidserver.pro.domain.model.EventIdGenerator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Service au premier plan (ForegroundService dataSync) maintenant les serveurs
 * SFTP, FTPS et FTP actifs lorsque l'application passe en arrière-plan.
 *
 * Intègre :
 * - Maintien CPU (WakeLock) + Wi-Fi haute performance (WIFI_MODE_FULL_LOW_LATENCY) optionnel.
 * - Annonce mDNS / Bonjour automatique via NsdManager.
 * - Minuteur d'arrêt automatique après inactivité pour économiser la batterie.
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
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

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
                startForegroundWithNotification("Démarrage des serveurs...")
                startAllConfiguredEngines()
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

    private fun startAllConfiguredEngines() {
        serviceScope.launch {
            val cfg = configRepository.configFlow.value
            val localIp = networkMonitor.getLocalIpv4Address()

            telemetryRepository.updateRuntimeState {
                it.copy(
                    status = ServerLifecycleStatus.STARTING,
                    localIpAddress = localIp,
                    lastError = null
                )
            }
            requestQuickTileRefresh()

            if (cfg.keepAwakeDuringTransfers) {
                acquirePerformanceLocks()
            } else {
                releasePerformanceLocks()
            }

            var sftpInfo = ProtocolRuntimeInfo(ProtocolType.SFTP, false, cfg.sftpPort)
            var ftpsInfo = ProtocolRuntimeInfo(ProtocolType.FTPS, false, cfg.ftpsPort)
            var ftpInfo = ProtocolRuntimeInfo(ProtocolType.FTP, false, cfg.ftpPort)
            val errors = mutableListOf<String>()

            if (cfg.sftpEnabled) {
                runCatching { sftpEngine.start(cfg.sftpPort) }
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
                runCatching { ftpEnginesManager.startFtps(cfg.ftpsPort, localIp) }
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
                runCatching { ftpEnginesManager.startFtp(cfg.ftpPort, localIp) }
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
                telemetryRepository.updateRuntimeState {
                    it.copy(
                        status = ServerLifecycleStatus.ERROR,
                        localIpAddress = localIp,
                        sftpStatus = sftpInfo,
                        ftpsStatus = ftpsInfo,
                        ftpStatus = ftpInfo,
                        lastError = errors.joinToString(" | ").ifBlank { "Aucun serveur n'a pu démarrer." }
                    )
                }
                releasePerformanceLocks()
                mdnsAdvertiser.unregisterAll()
                requestQuickTileRefresh()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }

            if (cfg.mdnsDiscoveryEnabled) {
                mdnsAdvertiser.registerServices(
                    sftpPort = if (sftpInfo.active) cfg.sftpPort else null,
                    ftpsPort = if (ftpsInfo.active) cfg.ftpsPort else null,
                    ftpPort = if (ftpInfo.active) cfg.ftpPort else null
                )
            } else {
                mdnsAdvertiser.unregisterAll()
            }

            telemetryRepository.updateRuntimeState {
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
            requestQuickTileRefresh()

            val summary = buildString {
                append(localIp)
                if (sftpInfo.active) append(" · SFTP:${cfg.sftpPort}")
                if (ftpsInfo.active) append(" · FTPS:${cfg.ftpsPort}")
                if (ftpInfo.active) append(" · FTP:${cfg.ftpPort}")
            }
            updateNotification(summary)
            startTelemetryLoop()
        }
    }

    private fun startTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var lastActivityMillis = System.currentTimeMillis()
            var ipRefreshTick = 0
            var cachedIp = networkMonitor.getLocalIpv4Address()
            while (isActive) {
                delay(1000L)
                val (upBps, downBps) = telemetryRepository.drainAndSampleSpeeds()
                val activeConn = sftpEngine.activeSessions + ftpEnginesManager.activeSessions
                if (++ipRefreshTick >= 10) {
                    cachedIp = networkMonitor.getLocalIpv4Address()
                    ipRefreshTick = 0
                }
                val ip = cachedIp

                val now = System.currentTimeMillis()
                if (activeConn > 0 || upBps > 0L || downBps > 0L) {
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
            }
        }
    }

    private fun stopServersAndSelf() {
        telemetryJob?.cancel()
        telemetryJob = null
        serviceScope.launch {
            telemetryRepository.updateRuntimeState {
                it.copy(status = ServerLifecycleStatus.STOPPING)
            }
            runCatching { mdnsAdvertiser.unregisterAll() }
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
            requestQuickTileRefresh()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        telemetryJob?.cancel()
        runCatching { mdnsAdvertiser.unregisterAll() }
        runCatching { sftpEngine.stop() }
        runCatching { ftpEnginesManager.stopAll() }
        releasePerformanceLocks()
        requestQuickTileRefresh()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquirePerformanceLocks() {
        if (wakeLock?.isHeld != true) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DroidServerPro::ServerLock")?.apply {
                setReferenceCounted(false)
                // Timeout de sécurité de 4 heures pour éviter un maintien infini
                acquire(4 * 60 * 60 * 1000L)
            }
        }
        if (wifiLock?.isHeld != true) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiLock = runCatching {
                wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "DroidServerPro::WifiLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()
        }
    }

    private fun releasePerformanceLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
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
    }
}
