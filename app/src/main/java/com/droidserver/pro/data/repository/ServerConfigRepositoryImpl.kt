// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.FtpsMode
import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.repository.ServerConfigRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServerConfigRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context
) : ServerConfigRepository {

    private val prefs: SharedPreferences = createEncryptedPrefs(context, "droidserver_config_prefs")
    private val persistLock = Any()

    private val _configFlow = MutableStateFlow(loadFromPrefs())
    override val configFlow: StateFlow<ServerConfig> = _configFlow.asStateFlow()

    override suspend fun updateConfig(transform: (ServerConfig) -> ServerConfig) {
        // Le chiffrement EncryptedSharedPreferences (Tink/Keystore) est coûteux :
        // il ne doit jamais s'exécuter sur le thread principal de l'UI.
        withContext(Dispatchers.IO) {
            synchronized(persistLock) {
                val updated = _configFlow.updateAndGet(transform)
                saveToPrefs(updated)
            }
        }
    }

    private fun loadFromPrefs(): ServerConfig {
        return ServerConfig(
            sftpEnabled = prefs.getBoolean("sftp_enabled", true),
            sftpPort = prefs.getInt("sftp_port", 2222),
            ftpsEnabled = prefs.getBoolean("ftps_enabled", false),
            ftpsPort = prefs.getInt("ftps_port", 2121),
            ftpsMode = runCatching {
                FtpsMode.valueOf(prefs.getString("ftps_mode", FtpsMode.EXPLICIT.name)!!)
            }.getOrDefault(FtpsMode.EXPLICIT),
            ftpEnabled = prefs.getBoolean("ftp_enabled", false),
            ftpPort = prefs.getInt("ftp_port", 2122),
            passivePortStart = prefs.getInt("passive_start", 50000),
            passivePortEnd = prefs.getInt("passive_end", 50050),
            activeModeEnabled = prefs.getBoolean("active_enabled", false),
            sharedFolderUri = prefs.getString("shared_uri", null),
            sharedFolderName = prefs.getString("shared_name", "Aucun dossier sélectionné")
                ?: "Aucun dossier sélectionné",
            accessMode = runCatching {
                AccessMode.valueOf(prefs.getString("access_mode", AccessMode.READ_WRITE.name)!!)
            }.getOrDefault(AccessMode.READ_WRITE),
            maxConcurrentConnections = prefs.getInt("max_conn", 8),
            maxFailedAttempts = prefs.getInt("max_failed", 5),
            lockoutDurationSeconds = prefs.getInt("lockout_sec", 300),
            allowPasswordAuth = prefs.getBoolean("allow_pwd", true),
            allowPublicKeyAuth = prefs.getBoolean("allow_pubkey", true),
            customPkcs12Uri = prefs.getString("custom_p12_uri", null),
            customPkcs12Label = prefs.getString(
                "custom_p12_label",
                "Certificat auto-signé géré (TLS 1.2 / 1.3)"
            ) ?: "Certificat auto-signé géré (TLS 1.2 / 1.3)",
            mdnsDiscoveryEnabled = prefs.getBoolean("mdns_enabled", true),
            keepAwakeDuringTransfers = prefs.getBoolean("keep_awake", true),
            idleAutoStopMinutes = prefs.getInt("idle_autostop_min", 30)
        )
    }

    private fun saveToPrefs(cfg: ServerConfig) {
        prefs.edit()
            .putBoolean("sftp_enabled", cfg.sftpEnabled)
            .putInt("sftp_port", cfg.sftpPort)
            .putBoolean("ftps_enabled", cfg.ftpsEnabled)
            .putInt("ftps_port", cfg.ftpsPort)
            .putString("ftps_mode", cfg.ftpsMode.name)
            .putBoolean("ftp_enabled", cfg.ftpEnabled)
            .putInt("ftp_port", cfg.ftpPort)
            .putInt("passive_start", cfg.passivePortStart)
            .putInt("passive_end", cfg.passivePortEnd)
            .putBoolean("active_enabled", cfg.activeModeEnabled)
            .putString("shared_uri", cfg.sharedFolderUri)
            .putString("shared_name", cfg.sharedFolderName)
            .putString("access_mode", cfg.accessMode.name)
            .putInt("max_conn", cfg.maxConcurrentConnections)
            .putInt("max_failed", cfg.maxFailedAttempts)
            .putInt("lockout_sec", cfg.lockoutDurationSeconds)
            .putBoolean("allow_pwd", cfg.allowPasswordAuth)
            .putBoolean("allow_pubkey", cfg.allowPublicKeyAuth)
            .putString("custom_p12_uri", cfg.customPkcs12Uri)
            .putString("custom_p12_label", cfg.customPkcs12Label)
            .putBoolean("mdns_enabled", cfg.mdnsDiscoveryEnabled)
            .putBoolean("keep_awake", cfg.keepAwakeDuringTransfers)
            .putInt("idle_autostop_min", cfg.idleAutoStopMinutes)
            .apply()
    }

    companion object {
        fun createEncryptedPrefs(context: Context, fileName: String): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                fileName,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
