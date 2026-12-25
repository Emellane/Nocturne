// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.model

enum class TransferDirection(val label: String) {
    UPLOAD("Réception (Client → Android)"),
    DOWNLOAD("Envoi (Android → Client)")
}

enum class LogLevel(val label: String) {
    INFO("INFO"),
    WARN("ALERTE"),
    ERROR("ERREUR"),
    SECURITY("SÉCURITÉ")
}

data class TransferRecord(
    val id: String,
    val timestampMillis: Long,
    val protocol: ProtocolType,
    val direction: TransferDirection,
    val fileName: String,
    val virtualPath: String = "",
    val bytesTransferred: Long,
    val durationMillis: Long,
    val clientIp: String,
    val success: Boolean,
    val errorMessage: String? = null
)

data class ServerLogEntry(
    val id: String,
    val timestampMillis: Long,
    val level: LogLevel,
    val protocol: ProtocolType?,
    val message: String,
    val clientIp: String? = null
)

data class SshAuthorizedKey(
    val id: String,
    val label: String,
    val algorithm: String,
    val fingerprintSha256: String,
    val publicKeyLine: String,
    val addedAtMillis: Long
)

data class ProtocolRuntimeInfo(
    val protocol: ProtocolType,
    val active: Boolean,
    val port: Int,
    val errorMessage: String? = null
)

data class ServerRuntimeState(
    val status: ServerLifecycleStatus = ServerLifecycleStatus.STOPPED,
    val localIpAddress: String = "127.0.0.1",
    val activeConnections: Int = 0,
    val uploadBytesPerSecond: Long = 0L,
    val downloadBytesPerSecond: Long = 0L,
    val totalBytesTransferred: Long = 0L,
    val sftpStatus: ProtocolRuntimeInfo = ProtocolRuntimeInfo(ProtocolType.SFTP, false, 2222),
    val ftpsStatus: ProtocolRuntimeInfo = ProtocolRuntimeInfo(ProtocolType.FTPS, false, 2121),
    val ftpStatus: ProtocolRuntimeInfo = ProtocolRuntimeInfo(ProtocolType.FTP, false, 2122),
    val lastError: String? = null,
    val startedAtMillis: Long? = null
)
