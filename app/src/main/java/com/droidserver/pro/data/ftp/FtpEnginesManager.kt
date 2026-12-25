// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.ftp

import android.content.Context
import android.net.Uri
import com.droidserver.pro.data.security.AndroidKeystoreCryptoManager
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.FtpsMode
import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.security.BruteForceGuard
import com.droidserver.pro.domain.model.EventIdGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import org.apache.ftpserver.ConnectionConfigFactory
import org.apache.ftpserver.DataConnectionConfigurationFactory
import org.apache.ftpserver.FtpServer
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.ftplet.Authentication
import org.apache.ftpserver.ftplet.AuthenticationFailedException
import org.apache.ftpserver.ftplet.Authority
import org.apache.ftpserver.ftplet.DefaultFtplet
import org.apache.ftpserver.ftplet.FtpReply
import org.apache.ftpserver.ftplet.FtpRequest
import org.apache.ftpserver.ftplet.FtpSession
import org.apache.ftpserver.ftplet.FtpletResult
import org.apache.ftpserver.ftplet.User
import org.apache.ftpserver.ftplet.UserManager
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.ssl.SslConfigurationFactory
import org.apache.ftpserver.usermanager.UsernamePasswordAuthentication
import org.apache.ftpserver.usermanager.impl.BaseUser
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission
import org.apache.ftpserver.usermanager.impl.TransferRatePermission
import org.apache.ftpserver.usermanager.impl.WritePermission
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gère les serveurs FTPS (TLS explicite/implicite) et FTP (non chiffré, désactivé par défaut)
 * via Apache FtpServer 1.2.0 avec authentification obligatoire et stockage SAF.
 */
@Singleton
class FtpEnginesManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ServerConfigRepository,
    private val credentialRepository: CredentialRepository,
    private val telemetryRepository: ServerTelemetryRepository,
    private val cryptoManager: AndroidKeystoreCryptoManager,
    private val safResolver: SafTreeResolver,
    private val bruteForceGuard: BruteForceGuard
) {
    private var ftpsServer: FtpServer? = null
    private var ftpServer: FtpServer? = null

    private val activeFtpsSessions = AtomicInteger(0)
    private val activeFtpSessions = AtomicInteger(0)

    val activeSessions: Int
        get() = activeFtpsSessions.get() + activeFtpSessions.get()

    @Synchronized
    fun startFtps(port: Int, localIp: String) {
        stopFtps()
        val cfg = configRepository.configFlow.value
        val server = buildServer(
            protocol = ProtocolType.FTPS,
            port = port,
            useTls = true,
            implicitSsl = cfg.ftpsMode == FtpsMode.IMPLICIT,
            localIp = localIp,
            sessionCounter = activeFtpsSessions
        )
        server.start()
        ftpsServer = server
        val modeLabel = if (cfg.ftpsMode == FtpsMode.IMPLICIT) "implicite" else "explicite AUTH TLS"
        log(ProtocolType.FTPS, LogLevel.INFO, "Serveur FTPS ($modeLabel) démarré sur le port $port")
    }

    @Synchronized
    fun startFtp(port: Int, localIp: String) {
        stopFtp()
        val server = buildServer(
            protocol = ProtocolType.FTP,
            port = port,
            useTls = false,
            implicitSsl = false,
            localIp = localIp,
            sessionCounter = activeFtpSessions
        )
        server.start()
        ftpServer = server
        log(
            ProtocolType.FTP,
            LogLevel.WARN,
            "Serveur FTP non chiffré démarré sur le port $port — les identifiants et fichiers circulent en clair sur le réseau."
        )
    }

    @Synchronized
    fun stopFtps() {
        val current = ftpsServer
        ftpsServer = null
        activeFtpsSessions.set(0)
        if (current != null) {
            runCatching { current.stop() }
            log(ProtocolType.FTPS, LogLevel.INFO, "Serveur FTPS arrêté")
        }
    }

    @Synchronized
    fun stopFtp() {
        val current = ftpServer
        ftpServer = null
        activeFtpSessions.set(0)
        if (current != null) {
            runCatching { current.stop() }
            log(ProtocolType.FTP, LogLevel.INFO, "Serveur FTP arrêté")
        }
    }

    @Synchronized
    fun stopAll() {
        stopFtps()
        stopFtp()
    }

    private fun buildServer(
        protocol: ProtocolType,
        port: Int,
        useTls: Boolean,
        implicitSsl: Boolean,
        localIp: String,
        sessionCounter: AtomicInteger
    ): FtpServer {
        val cfg = configRepository.configFlow.value
        val factory = FtpServerFactory()

        val connConfig = ConnectionConfigFactory().apply {
            isAnonymousLoginEnabled = false
            maxLogins = cfg.maxConcurrentConnections
            maxAnonymousLogins = 0
            maxLoginFailures = cfg.maxFailedAttempts
            loginFailureDelay = 500
        }
        factory.connectionConfig = connConfig.createConnectionConfig()

        val dataConnFactory = DataConnectionConfigurationFactory().apply {
            passivePorts = "${cfg.passivePortStart}-${cfg.passivePortEnd}"
            isActiveEnabled = cfg.activeModeEnabled
            isActiveIpCheck = true
            idleTime = 120
        }

        val listenerFactory = ListenerFactory().apply {
            this.port = port
            this.idleTimeout = 300
            this.dataConnectionConfiguration = dataConnFactory.createDataConnectionConfiguration()

            if (useTls) {
                val (ksFile, ksPass) = resolveTlsKeyStore(cfg.customPkcs12Uri, localIp)
                val sslFactory = SslConfigurationFactory().apply {
                    keystoreFile = ksFile
                    keystorePassword = String(ksPass)
                    keystoreType = "PKCS12"
                }
                this.sslConfiguration = sslFactory.createSslConfiguration()
                this.isImplicitSsl = implicitSsl
            }
        }
        factory.addListener("default", listenerFactory.createListener())

        factory.userManager = DroidFtpUserManager(
            protocol = protocol,
            configRepository = configRepository,
            credentialRepository = credentialRepository,
            bruteForceGuard = bruteForceGuard
        )

        factory.fileSystem = SafFtpFileSystemFactory(
            resolver = safResolver,
            rootUriProvider = { configRepository.configFlow.value.sharedFolderUri },
            accessModeProvider = { configRepository.configFlow.value.accessMode },
            protocol = protocol,
            onBytesDelta = { bytes, isUpload ->
                if (isUpload) {
                    telemetryRepository.addActiveBytes(uploadDelta = bytes, downloadDelta = 0L)
                } else {
                    telemetryRepository.addActiveBytes(uploadDelta = 0L, downloadDelta = bytes)
                }
            },
            onTransferCompleted = { record ->
                telemetryRepository.recordTransfer(record)
            }
        )

        factory.ftplets = mapOf(
            "auditFtplet" to object : DefaultFtplet() {
                override fun onConnect(session: FtpSession): FtpletResult {
                    val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                    if (bruteForceGuard.isBlocked(ip)) {
                        log(protocol, LogLevel.SECURITY, "Connexion $protocol refusée (IP bannie $ip)", ip)
                        return FtpletResult.DISCONNECT
                    }
                    val count = sessionCounter.incrementAndGet()
                    log(protocol, LogLevel.INFO, "Connexion $protocol ouverte depuis $ip ($count actives)", ip)
                    return FtpletResult.DEFAULT
                }

                override fun onDisconnect(session: FtpSession): FtpletResult {
                    val count = sessionCounter.updateAndGet { prev -> (prev - 1).coerceAtLeast(0) }
                    val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                    log(protocol, LogLevel.INFO, "Session $protocol fermée ($ip, $count actives)", ip)
                    return FtpletResult.DEFAULT
                }

                override fun onLogin(session: FtpSession, request: FtpRequest): FtpletResult {
                    val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                    val user = session.user?.name ?: "inconnu"
                    bruteForceGuard.recordSuccess(ip, protocol, user)
                    return FtpletResult.DEFAULT
                }

                override fun afterCommand(session: FtpSession, request: FtpRequest, reply: FtpReply): FtpletResult {
                    if (request.command.equals("PASS", ignoreCase = true) && reply.code == 530) {
                        val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                        val attemptedUser = session.userArgument?.takeIf { it.isNotBlank() } ?: "inconnu"
                        bruteForceGuard.recordFailure(ip, protocol, attemptedUser)
                        if (bruteForceGuard.isBlocked(ip)) {
                            return FtpletResult.DISCONNECT
                        }
                    }
                    return FtpletResult.DEFAULT
                }
            }
        )

        return factory.createServer()
    }

    private fun resolveTlsKeyStore(customUri: String?, localIp: String): Pair<File, CharArray> {
        if (!customUri.isNullOrBlank()) {
            val imported = runCatching {
                val dest = File(context.filesDir, "custom_ftps.p12")
                context.contentResolver.openInputStream(Uri.parse(customUri))?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                if (dest.exists() && dest.length() > 0L) dest else null
            }.getOrNull()
            if (imported != null) {
                return imported to CharArray(0)
            }
        }
        return cryptoManager.getOrCreateTlsKeyStore(localIp)
    }

    private fun log(protocol: ProtocolType, level: LogLevel, message: String, ip: String? = null) {
        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = System.currentTimeMillis(),
                level = level,
                protocol = protocol,
                message = message,
                clientIp = ip
            )
        )
    }
}

private class DroidFtpUserManager(
    private val protocol: ProtocolType,
    private val configRepository: ServerConfigRepository,
    private val credentialRepository: CredentialRepository,
    private val bruteForceGuard: BruteForceGuard
) : UserManager {

    override fun getUserByName(username: String): User? {
        if (username != credentialRepository.usernameFlow.value) return null
        return buildDomainUser(username)
    }

    override fun getAllUserNames(): Array<String> = arrayOf(credentialRepository.usernameFlow.value)

    override fun delete(username: String) = Unit

    override fun save(user: User) = Unit

    override fun doesExist(username: String): Boolean = username == credentialRepository.usernameFlow.value

    override fun authenticate(authentication: Authentication): User {
        if (!configRepository.configFlow.value.allowPasswordAuth) {
            throw AuthenticationFailedException("Authentification par mot de passe désactivée")
        }
        val up = authentication as? UsernamePasswordAuthentication
            ?: throw AuthenticationFailedException("Authentification par identifiant/mot de passe requise")

        val username = up.username.orEmpty()
        val password = up.password.orEmpty()
        val chars = password.toCharArray()
        val valid = try {
            credentialRepository.verifyPassword(username, chars)
        } finally {
            chars.fill('\u0000')
        }

        if (!valid) {
            throw AuthenticationFailedException("Identifiants invalides")
        }
        return buildDomainUser(username)
    }

    override fun getAdminName(): String = credentialRepository.usernameFlow.value

    override fun isAdmin(username: String): Boolean = username == credentialRepository.usernameFlow.value

    private fun buildDomainUser(username: String): User {
        val cfg = configRepository.configFlow.value
        val authorities = mutableListOf<Authority>(
            ConcurrentLoginPermission(cfg.maxConcurrentConnections, cfg.maxConcurrentConnections),
            TransferRatePermission(0, 0)
        )
        if (cfg.accessMode == AccessMode.READ_WRITE) {
            authorities.add(WritePermission())
        }
        return BaseUser().apply {
            name = username
            enabled = true
            homeDirectory = "/"
            maxIdleTime = 300
            this.authorities = authorities
        }
    }
}
