// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidserver.pro.data.security.AndroidKeystoreCryptoManager
import com.droidserver.pro.data.sftp.SftpServerEngine
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.security.BruteForceGuard
import kotlinx.coroutines.flow.MutableStateFlow
import org.apache.sshd.common.util.OsUtils
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentés à exécuter sur appareil ou émulateur Android 14+ (API 34+) :
 * vérifient l'initialisation Android d'Apache MINA SSHD (ServerBuilder, user.home, Keystore)
 * et le cycle démarrage / arrêt / redémarrage du serveur SFTP sur le port 2222.
 */
@RunWith(AndroidJUnit4::class)
class SafAndServiceInstrumentedTest {

    @Test
    fun sftpEngineStartsStopsAndRestartsOnPort2222WithoutServerBuilderCrash() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        DroidServerApplication.configureAndroidSshEnvironment(context)

        assertTrue(OsUtils.isAndroid())
        assertFalse(System.getProperty("user.home").isNullOrBlank())

        val crypto = AndroidKeystoreCryptoManager(context)
        val fp = crypto.getHostKeyFingerprintSha256()
        assertTrue(fp.startsWith("SHA256:"))

        val backingConfigFlow = MutableStateFlow(ServerConfig(sftpEnabled = true, sftpPort = 2222))
        val configRepo = object : ServerConfigRepository {
            override val configFlow = backingConfigFlow
            override suspend fun updateConfig(transform: (ServerConfig) -> ServerConfig) {
                backingConfigFlow.value = transform(backingConfigFlow.value)
            }
        }
        val credRepo = object : CredentialRepository {
            override val usernameFlow = MutableStateFlow("android")
            override val hasPasswordConfiguredFlow = MutableStateFlow(false)
            override val authorizedKeysFlow = MutableStateFlow(emptyList<com.droidserver.pro.domain.model.SshAuthorizedKey>())
            override suspend fun setUsername(username: String) = Unit
            override suspend fun setPassword(rawPassword: CharArray) = Unit
            override fun generateRandomPassword(length: Int) = "TestPassword123!"
            override fun verifyPassword(username: String, password: CharArray) = false
            override suspend fun addAuthorizedKey(label: String, openSshPublicKey: String) =
                Result.failure<com.droidserver.pro.domain.model.SshAuthorizedKey>(UnsupportedOperationException())
            override suspend fun removeAuthorizedKey(keyId: String) = Unit
            override fun verifyPublicKey(username: String, key: java.security.PublicKey) = false
        }
        val telemetryRepo = object : ServerTelemetryRepository {
            override val runtimeState = MutableStateFlow(com.droidserver.pro.domain.model.ServerRuntimeState())
            override val transferHistory = MutableStateFlow(emptyList<com.droidserver.pro.domain.model.TransferRecord>())
            override val serverLogs = MutableStateFlow(emptyList<com.droidserver.pro.domain.model.ServerLogEntry>())
            override fun updateRuntimeState(transform: (com.droidserver.pro.domain.model.ServerRuntimeState) -> com.droidserver.pro.domain.model.ServerRuntimeState) = Unit
            override fun recordTransfer(record: com.droidserver.pro.domain.model.TransferRecord) = Unit
            override fun appendLog(entry: com.droidserver.pro.domain.model.ServerLogEntry) = Unit
            override fun clearLogs() = Unit
            override fun clearTransfers() = Unit
            override fun addActiveBytes(uploadDelta: Long, downloadDelta: Long) = Unit
        }

        val engine = SftpServerEngine(
            context = context,
            configRepository = configRepo,
            credentialRepository = credRepo,
            telemetryRepository = telemetryRepo,
            cryptoManager = crypto,
            safResolver = SafTreeResolver(context),
            bruteForceGuard = BruteForceGuard(configRepo, telemetryRepo)
        )

        engine.start(2222)
        engine.stop()
        engine.start(2222)
        engine.stop()
    }
}
