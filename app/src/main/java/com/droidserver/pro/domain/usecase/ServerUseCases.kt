// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.usecase

import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerController
import com.droidserver.pro.domain.repository.StorageRepository
import javax.inject.Inject

sealed interface StartValidationResult {
    data object Ready : StartValidationResult
    data class Blocked(val reason: String) : StartValidationResult
}

class ValidateServerStartupUseCase @Inject constructor(
    private val configRepository: ServerConfigRepository,
    private val credentialRepository: CredentialRepository,
    private val storageRepository: StorageRepository
) {
    operator fun invoke(): StartValidationResult {
        val config = configRepository.configFlow.value

        if (!config.hasAnyProtocolEnabled) {
            return StartValidationResult.Blocked(
                "Activez au moins un protocole (SFTP, FTPS ou FTP) avant de démarrer."
            )
        }

        if (!storageRepository.hasValidSharedFolder()) {
            return StartValidationResult.Blocked(
                "Sélectionnez d'abord un dossier partagé via le sélecteur Android (SAF)."
            )
        }

        val hasPassword = credentialRepository.hasPasswordConfiguredFlow.value
        val hasKeys = credentialRepository.authorizedKeysFlow.value.isNotEmpty()
        val sftpCanAuth = (config.allowPasswordAuth && hasPassword) || (config.allowPublicKeyAuth && hasKeys)
        val ftpCanAuth = config.allowPasswordAuth && hasPassword

        if (config.sftpEnabled && !sftpCanAuth) {
            return StartValidationResult.Blocked(
                "Configurez un mot de passe ou activez une clé publique SSH autorisée pour SFTP."
            )
        }
        if ((config.ftpsEnabled || config.ftpEnabled) && !ftpCanAuth) {
            return StartValidationResult.Blocked(
                "FTPS et FTP nécessitent un mot de passe configuré avec l'authentification par mot de passe activée."
            )
        }

        val ports = buildList {
            if (config.sftpEnabled) add("SFTP" to config.sftpPort)
            if (config.ftpsEnabled) add("FTPS" to config.ftpsPort)
            if (config.ftpEnabled) add("FTP" to config.ftpPort)
        }
        for ((name, port) in ports) {
            if (port !in 1024..65535) {
                return StartValidationResult.Blocked(
                    "Le port $name ($port) doit être compris entre 1024 et 65535 sur Android sans root."
                )
            }
        }
        if (ports.map { it.second }.distinct().size != ports.size) {
            return StartValidationResult.Blocked(
                "Deux protocoles activés utilisent le même numéro de port."
            )
        }

        if (config.ftpsEnabled || config.ftpEnabled) {
            val passiveStart = config.passivePortStart
            val passiveEnd = config.passivePortEnd
            if (passiveStart !in 1024..65535 || passiveEnd !in 1024..65535) {
                return StartValidationResult.Blocked(
                    "La plage de ports passifs ($passiveStart-$passiveEnd) doit être comprise entre 1024 et 65535."
                )
            }
            if (passiveStart > passiveEnd) {
                return StartValidationResult.Blocked(
                    "Le port passif de début ($passiveStart) doit être inférieur ou égal au port passif de fin ($passiveEnd)."
                )
            }
            for ((name, port) in ports) {
                if (port in passiveStart..passiveEnd) {
                    return StartValidationResult.Blocked(
                        "La plage de ports passifs ($passiveStart-$passiveEnd) ne doit pas inclure le port $name ($port)."
                    )
                }
            }
        }

        return StartValidationResult.Ready
    }
}

class ToggleServerUseCase @Inject constructor(
    private val validateStartup: ValidateServerStartupUseCase,
    private val serverController: ServerController
) {
    fun start(): StartValidationResult {
        val validation = validateStartup()
        if (validation is StartValidationResult.Ready) {
            serverController.startServers()
        }
        return validation
    }

    fun stop() {
        serverController.stopServers()
    }
}
