// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.sftp

import android.content.Context
import android.util.Log
import com.droidserver.pro.DroidServerApplication
import com.droidserver.pro.data.security.AndroidKeystoreCryptoManager
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.security.BruteForceGuard
import com.droidserver.pro.domain.model.EventIdGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import org.apache.sshd.common.file.FileSystemFactory
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory
import org.apache.sshd.common.session.Session
import org.apache.sshd.common.session.SessionContext
import org.apache.sshd.common.session.SessionListener
import org.apache.sshd.core.CoreModuleProperties
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator
import org.apache.sshd.server.session.ServerSession
import org.apache.sshd.sftp.server.SftpEventListener
import org.apache.sshd.sftp.server.SftpSubsystemFactory
import java.nio.file.CopyOption
import java.nio.file.FileSystem
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Moteur SFTP réel basé sur Apache MINA SSHD (SSHv2 + sous-système SFTP v3-v6).
 * Compatible avec WinSCP, FileZilla et OpenSSH.
 */
@Singleton
class SftpServerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ServerConfigRepository,
    private val credentialRepository: CredentialRepository,
    private val telemetryRepository: ServerTelemetryRepository,
    private val cryptoManager: AndroidKeystoreCryptoManager,
    private val safResolver: SafTreeResolver,
    private val bruteForceGuard: BruteForceGuard
) {
    private var sshServer: SshServer? = null
    private companion object {
        const val TAG = "NocturneSftp"
    }

    private val activeSessionCount = AtomicInteger(0)
    private val countedSessions: MutableSet<Session> = ConcurrentHashMap.newKeySet()

    val activeSessions: Int
        get() = activeSessionCount.get()

    @Synchronized
    fun start(port: Int) {
        try {
            startInternal(port)
        } catch (t: Throwable) {
            Log.e(TAG, "Échec démarrage SFTP sur le port $port", t)
            throw IllegalStateException("Échec SFTP (port $port) : ${describeError(t)}", t)
        }
    }

    private fun startInternal(port: Int) {
        stop()

        // Garantit user.home, PathUtils, OsUtils et les fournisseurs crypto AVANT ServerBuilder.<clinit>.
        // Lève une erreur explicite (cause réelle) si l'environnement Android n'est pas prêt.
        DroidServerApplication.ensureAndroidSshEnvironment(context)

        // Force le transport NIO2 intégré d'Android (java.nio.channels.AsynchronousSocketChannel)
        System.setProperty(
            "org.apache.sshd.common.io.IoServiceFactoryFactory",
            Nio2ServiceFactoryFactory::class.java.name
        )

        val server = SshServer.setUpDefaultServer().apply {
            CoreModuleProperties.SOCKET_REUSEADDR.set(this, true)
            this.port = port
            this.host = "0.0.0.0"
            this.ioServiceFactoryFactory = Nio2ServiceFactoryFactory()
            this.keyPairProvider = cryptoManager
            // Serveur SFTP uniquement (aucun shell interactif ni commande distante)
            this.shellFactory = null
            this.commandFactory = null

            // Authentification par mot de passe (avec vérification anti-force-brute)
            this.passwordAuthenticator = PasswordAuthenticator { username, password, session ->
                val cfg = configRepository.configFlow.value
                if (!cfg.allowPasswordAuth) return@PasswordAuthenticator false
                val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                if (bruteForceGuard.isBlocked(ip)) {
                    logSecurity("Connexion SFTP refusée (IP bloquée) depuis $ip", ip)
                    return@PasswordAuthenticator false
                }
                val chars = password.toCharArray()
                val valid = try {
                    credentialRepository.verifyPassword(username, chars)
                } finally {
                    chars.fill('\u0000')
                }
                if (valid) {
                    bruteForceGuard.recordSuccess(ip, ProtocolType.SFTP, username)
                } else {
                    bruteForceGuard.recordFailure(ip, ProtocolType.SFTP, username)
                }
                valid
            }

            // Authentification par clé publique SSH
            this.publickeyAuthenticator = PublickeyAuthenticator { username, key, session ->
                val cfg = configRepository.configFlow.value
                if (!cfg.allowPublicKeyAuth) return@PublickeyAuthenticator false
                val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                if (bruteForceGuard.isBlocked(ip)) {
                    logSecurity("Clé publique SFTP refusée (IP bloquée) depuis $ip", ip)
                    return@PublickeyAuthenticator false
                }
                val valid = credentialRepository.verifyPublicKey(username, key)
                if (valid) {
                    bruteForceGuard.recordSuccess(ip, ProtocolType.SFTP, username)
                } else {
                    bruteForceGuard.recordFailure(ip, ProtocolType.SFTP, username)
                }
                valid
            }

            // Système de fichiers SAF isolé par session
            this.fileSystemFactory = object : FileSystemFactory {
                override fun getUserHomeDir(session: SessionContext?): Path? = null

                override fun createFileSystem(session: SessionContext): FileSystem {
                    val ip = (session as? ServerSession)?.clientAddress?.toString()
                        ?.let { BruteForceGuard.normalizeIp(it) } ?: "inconnu"
                    val provider = SafNioFileSystemProvider(
                        resolver = safResolver,
                        rootUriProvider = { configRepository.configFlow.value.sharedFolderUri },
                        accessModeProvider = { configRepository.configFlow.value.accessMode },
                        usernameProvider = { credentialRepository.usernameFlow.value },
                        clientIp = ip,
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
                    return provider.rootFileSystem()
                }
            }

            // Sous-système SFTP avec journalisation des événements fichiers
            val sftpFactory = SftpSubsystemFactory.Builder().build().apply {
                addSftpEventListener(object : SftpEventListener {
                    override fun creating(session: ServerSession, path: Path, attrs: Map<String, *>) {
                        val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                        logInfo("Création/ouverture SFTP : $path", ip)
                    }

                    override fun moved(
                        session: ServerSession,
                        srcPath: Path,
                        dstPath: Path,
                        opts: Collection<CopyOption>,
                        thrown: Throwable?
                    ) {
                        val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                        if (thrown == null) {
                            logInfo("Renommage/déplacement SFTP : $srcPath → $dstPath", ip)
                        } else {
                            logWarn("Échec déplacement SFTP ($srcPath) : ${thrown.message}", ip)
                        }
                    }

                    override fun removed(session: ServerSession, path: Path, isDirectory: Boolean, thrown: Throwable?) {
                        val ip = BruteForceGuard.normalizeIp(session.clientAddress?.toString().orEmpty())
                        if (thrown == null) {
                            logInfo("Suppression SFTP : $path", ip)
                        } else {
                            logWarn("Échec suppression SFTP ($path) : ${thrown.message}", ip)
                        }
                    }
                })
            }
            this.subsystemFactories = listOf(sftpFactory)

            // Limitation du nombre de connexions simultanées et suivi des sessions
            addSessionListener(object : SessionListener {
                override fun sessionCreated(session: Session) {
                    val ip = BruteForceGuard.normalizeIp(session.ioSession.remoteAddress?.toString().orEmpty())
                    val max = configRepository.configFlow.value.maxConcurrentConnections
                    if (bruteForceGuard.isBlocked(ip)) {
                        logSecurity("Connexion SFTP rejetée immédiatement (IP bannie $ip)", ip)
                        session.close(true)
                        return
                    }
                    countedSessions.add(session)
                    val count = activeSessionCount.incrementAndGet()
                    if (count > max) {
                        if (countedSessions.remove(session)) {
                            activeSessionCount.updateAndGet { prev -> (prev - 1).coerceAtLeast(0) }
                        }
                        logSecurity("Limite de connexions SFTP atteinte ($max max), rejet de $ip", ip)
                        session.close(true)
                        return
                    }
                    logInfo("Nouvelle session SFTP depuis $ip ($count actives)", ip)
                }

                override fun sessionClosed(session: Session) {
                    // Seules les sessions ayant incrémenté le compteur le décrémentent : une
                    // session rejetée (IP bannie, limite atteinte) ne fausse pas le total.
                    val current = if (countedSessions.remove(session)) {
                        activeSessionCount.updateAndGet { prev -> (prev - 1).coerceAtLeast(0) }
                    } else {
                        activeSessionCount.get()
                    }
                    val ip = BruteForceGuard.normalizeIp(session.ioSession.remoteAddress?.toString().orEmpty())
                    logInfo("Session SFTP fermée ($ip, $current actives)", ip)
                }

                override fun sessionException(session: Session, t: Throwable) {
                    val ip = BruteForceGuard.normalizeIp(session.ioSession.remoteAddress?.toString().orEmpty())
                    logWarn("Erreur session SFTP ($ip) : ${t.message ?: t.javaClass.simpleName}", ip)
                }
            })
        }

        // Pré-génération / chargement de la clé d'hôte avant l'ouverture du socket
        cryptoManager.getOrCreateHostKeyPair()
        server.start()
        sshServer = server

        logInfo("Serveur SFTP démarré sur le port $port (empreinte ${cryptoManager.getHostKeyFingerprintSha256()})")
    }

    @Synchronized
    fun stop() {
        val current = sshServer
        sshServer = null
        countedSessions.clear()
        activeSessionCount.set(0)
        if (current != null) {
            runCatching { current.stop(true) }
            logInfo("Serveur SFTP arrêté")
        }
    }

    private fun describeError(t: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = t
        var depth = 0
        while (current != null && depth < 5) {
            val msg = current.message?.trim().orEmpty()
            parts += current.javaClass.simpleName + if (msg.isEmpty()) "" else ": $msg"
            current = current.cause
            depth++
        }
        return parts.joinToString(" -> ")
    }

    private fun logInfo(message: String, ip: String? = null) {
        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.INFO,
                protocol = ProtocolType.SFTP,
                message = message,
                clientIp = ip
            )
        )
    }

    private fun logWarn(message: String, ip: String? = null) {
        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.WARN,
                protocol = ProtocolType.SFTP,
                message = message,
                clientIp = ip
            )
        )
    }

    private fun logSecurity(message: String, ip: String? = null) {
        telemetryRepository.appendLog(
            ServerLogEntry(
                id = EventIdGenerator.next(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.SECURITY,
                protocol = ProtocolType.SFTP,
                message = message,
                clientIp = ip
            )
        )
    }
}
