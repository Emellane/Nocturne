// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.model.EventIdGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Annonce les services SFTP, FTPS et FTP sur le réseau local via mDNS / Bonjour (Android NsdManager)
 * afin que macOS Finder, Linux Nautilus ou d'autres clients détectent automatiquement le téléphone.
 */
@Singleton
class MdnsServiceAdvertiser @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telemetryRepository: ServerTelemetryRepository
) {
    private val nsdManager: NsdManager? by lazy {
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }

    private val activeListeners = CopyOnWriteArrayList<NsdManager.RegistrationListener>()

    fun registerServices(
        sftpPort: Int?,
        ftpsPort: Int?,
        ftpPort: Int?
    ) {
        unregisterAll()
        val manager = nsdManager ?: return

        sftpPort?.let { port ->
            registerSingle(manager, "Nocturne SFTP", "_sftp-ssh._tcp.", port, ProtocolType.SFTP)
        }
        ftpsPort?.let { port ->
            registerSingle(manager, "Nocturne FTPS", "_ftps._tcp.", port, ProtocolType.FTPS)
        }
        ftpPort?.let { port ->
            registerSingle(manager, "Nocturne FTP", "_ftp._tcp.", port, ProtocolType.FTP)
        }
    }

    fun unregisterAll() {
        val manager = nsdManager ?: return
        val snapshot = activeListeners.toList()
        activeListeners.clear()
        snapshot.forEach { listener ->
            runCatching { manager.unregisterService(listener) }
        }
    }

    private fun registerSingle(
        manager: NsdManager,
        serviceName: String,
        serviceType: String,
        port: Int,
        protocol: ProtocolType
    ) {
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = serviceType
            this.port = port
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(registeredInfo: NsdServiceInfo) {
                telemetryRepository.appendLog(
                    ServerLogEntry(
                        id = EventIdGenerator.next(),
                        timestampMillis = System.currentTimeMillis(),
                        level = LogLevel.INFO,
                        protocol = protocol,
                        message = "Annonce mDNS active : ${registeredInfo.serviceName} ($serviceType:$port)"
                    )
                )
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                activeListeners.remove(this)
                telemetryRepository.appendLog(
                    ServerLogEntry(
                        id = EventIdGenerator.next(),
                        timestampMillis = System.currentTimeMillis(),
                        level = LogLevel.WARN,
                        protocol = protocol,
                        message = "Annonce mDNS indisponible ($serviceType, code $errorCode)"
                    )
                )
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }

        activeListeners.add(listener)
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            activeListeners.remove(listener)
        }
    }
}
