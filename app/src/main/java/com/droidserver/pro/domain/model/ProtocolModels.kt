// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.model

enum class ProtocolType(val displayName: String) {
    SFTP("SFTP"),
    FTPS("FTPS"),
    FTP("FTP")
}

enum class AccessMode(val label: String) {
    READ_ONLY("Lecture seule"),
    READ_WRITE("Lecture et écriture")
}

enum class FtpsMode(val label: String) {
    EXPLICIT("Explicite (AUTH TLS)"),
    IMPLICIT("Implicite (TLS direct)")
}

enum class ServerLifecycleStatus(val label: String) {
    STOPPED("Arrêté"),
    STARTING("Démarrage..."),
    RUNNING("Démarré"),
    STOPPING("Arrêt..."),
    ERROR("Erreur")
}
