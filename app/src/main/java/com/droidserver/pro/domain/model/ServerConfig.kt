// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.model

data class ServerConfig(
    val sftpEnabled: Boolean = true,
    val sftpPort: Int = 2222,
    val ftpsEnabled: Boolean = false,
    val ftpsPort: Int = 2121,
    val ftpsMode: FtpsMode = FtpsMode.EXPLICIT,
    val ftpEnabled: Boolean = false, // Désactivé par défaut pour des raisons de sécurité
    val ftpPort: Int = 2122,
    val passivePortStart: Int = 50000,
    val passivePortEnd: Int = 50050,
    val activeModeEnabled: Boolean = false,
    val sharedFolderUri: String? = null,
    val sharedFolderName: String = "Aucun dossier sélectionné",
    val accessMode: AccessMode = AccessMode.READ_WRITE,
    val maxConcurrentConnections: Int = 8,
    val maxFailedAttempts: Int = 5,
    val lockoutDurationSeconds: Int = 300,
    val allowPasswordAuth: Boolean = true,
    val allowPublicKeyAuth: Boolean = true,
    val customPkcs12Uri: String? = null,
    val customPkcs12Label: String = "Certificat auto-signé géré (TLS 1.2 / 1.3)",
    val mdnsDiscoveryEnabled: Boolean = true,
    val keepAwakeDuringTransfers: Boolean = true,
    val idleAutoStopMinutes: Int = 30
) {
    val hasAnyProtocolEnabled: Boolean
        get() = sftpEnabled || ftpsEnabled || ftpEnabled
}
