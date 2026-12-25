// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.sftp

import android.content.Context
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.security.OpenSshPublicKeyParser
import io.mockk.mockk
import net.i2p.crypto.eddsa.EdDSASecurityProvider
import org.apache.sshd.client.SshClient
import org.apache.sshd.client.keyverifier.AcceptAllServerKeyVerifier
import org.apache.sshd.common.SshException
import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory
import org.apache.sshd.common.keyprovider.AbstractKeyPairProvider
import org.apache.sshd.common.session.SessionContext
import org.apache.sshd.common.util.OsUtils
import org.apache.sshd.common.util.io.PathUtils
import org.apache.sshd.core.CoreModuleProperties
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator
import org.apache.sshd.sftp.client.SftpClientFactory
import org.apache.sshd.sftp.server.SftpSubsystemFactory
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.ServerSocket
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Security

/**
 * Tests d'intégration JVM réels avec Apache MINA SSHD (serveur + véritable client SFTP) :
 * - Démarrage sur le port TCP 2222 (avec repli si le port 2222 de la machine de CI est déjà occupé).
 * - Authentification par clés publiques Ed25519 & RSA (sans mot de passe).
 * - Refus des clés non autorisées.
 * - Upload, download, création/listage/renommage/suppression de fichiers et dossiers.
 * - Arrêt et redémarrage propre du serveur sur le même port.
 * - Résolution de chemins relatifs/absolus dans SafNioPath.
 */
class SftpServerIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    companion object {
        @JvmStatic
        @BeforeClass
        fun initCryptoAndSshEnv() {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
            if (Security.getProvider(EdDSASecurityProvider.PROVIDER_NAME) == null) {
                Security.addProvider(EdDSASecurityProvider())
            }
            OsUtils.setCurrentUser("android")
        }
    }

    @Test
    fun `SafNioPath resolves relative and absolute child paths correctly`() {
        val resolver = SafTreeResolver(mockk<Context>(relaxed = true))
        val provider = SafNioFileSystemProvider(
            resolver = resolver,
            rootUriProvider = { "content://mock/tree" },
            accessModeProvider = { AccessMode.READ_WRITE },
            usernameProvider = { "android" },
            clientIp = "127.0.0.1",
            onBytesDelta = { _, _ -> },
            onTransferCompleted = {}
        )
        val fs = provider.rootFileSystem()
        val parent = fs.getPath("/Docs/2026")
        val fileName = fs.getPath("/temp/rapport.pdf").fileName!!
        assertFalse(fileName.isAbsolute)
        assertEquals("/Docs/2026/rapport.pdf", parent.resolve(fileName).toString())

        val absoluteOther = fs.getPath("/Photos/img.jpg")
        assertTrue(absoluteOther.isAbsolute)
        assertEquals("/Photos/img.jpg", parent.resolve(absoluteOther).toString())
    }

    @Test
    fun `starts SFTP on port 2222, authenticates with pubkeys, transfers files and restarts cleanly`() {
        val sshHome = tempFolder.newFolder("sshd-home")
        val rootDir = tempFolder.newFolder("sftp-root")
        System.setProperty("user.home", sshHome.absolutePath)
        PathUtils.setUserHomeFolderResolver { sshHome.toPath() }

        val hostKeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val authorizedEdKey = KeyPairGenerator.getInstance("EdDSA", EdDSASecurityProvider.PROVIDER_NAME).generateKeyPair()
        val authorizedRsaKey = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val unauthorizedEdKey = KeyPairGenerator.getInstance("EdDSA", EdDSASecurityProvider.PROVIDER_NAME).generateKeyPair()

        val authorizedLines = listOf(
            OpenSshPublicKeyParser.parse(OpenSshPublicKeyParser.toOpenSshLine(authorizedEdKey.public, "ed-client")).canonicalLine,
            OpenSshPublicKeyParser.parse(OpenSshPublicKeyParser.toOpenSshLine(authorizedRsaKey.public, "rsa-client")).canonicalLine
        )

        val port = pickPortPreferring2222()

        fun buildServer(): SshServer = SshServer.setUpDefaultServer().apply {
            CoreModuleProperties.SOCKET_REUSEADDR.set(this, true)
            this.host = "127.0.0.1"
            this.port = port
            this.ioServiceFactoryFactory = Nio2ServiceFactoryFactory()
            this.keyPairProvider = object : AbstractKeyPairProvider() {
                override fun loadKeys(session: SessionContext?): Iterable<KeyPair> = listOf(hostKeyPair)
            }
            this.shellFactory = null
            this.commandFactory = null
            this.passwordAuthenticator = null
            this.publickeyAuthenticator = PublickeyAuthenticator { username, key, _ ->
                username == "android" && authorizedLines.any { OpenSshPublicKeyParser.matches(it, key) }
            }
            this.fileSystemFactory = VirtualFileSystemFactory(rootDir.toPath())
            this.subsystemFactories = listOf(SftpSubsystemFactory.Builder().build())
        }

        val server = buildServer()
        server.start()

        try {
            SshClient.setUpDefaultClient().use { client ->
                client.serverKeyVerifier = AcceptAllServerKeyVerifier.INSTANCE
                client.start()

                // 1. Connexion autorisée Ed25519 + opérations SFTP complètes (upload, download, mkdir, rename, delete)
                val payload = "DroidServer Pro SFTP payload 2026 🚀".toByteArray(Charsets.UTF_8)
                connectAndVerify(client, port, authorizedEdKey) { session ->
                    SftpClientFactory.instance().createSftpClient(session).use { sftp ->
                        sftp.mkdir("/docs")
                        sftp.write("/docs/hello.txt").use { out -> out.write(payload) }

                        val downloaded = sftp.read("/docs/hello.txt").use { it.readBytes() }
                        assertArrayEquals(payload, downloaded)

                        sftp.rename("/docs/hello.txt", "/docs/renamed.txt")
                        val names = sftp.readDir("/docs").map { it.filename }
                        assertTrue(names.contains("renamed.txt"))

                        sftp.remove("/docs/renamed.txt")
                        sftp.rename("/docs", "/docs_archive")
                        sftp.rmdir("/docs_archive")
                    }
                }

                // 2. Deuxième clé publique autorisée (RSA) fonctionne simultanément
                connectAndVerify(client, port, authorizedRsaKey) { session ->
                    assertTrue(session.isAuthenticated)
                }

                // 3. Clé publique non autorisée refusée
                try {
                    connectAndVerify(client, port, unauthorizedEdKey) { _ ->
                        fail("Une clé publique non autorisée ne doit pas être acceptée")
                    }
                } catch (_: SshException) {
                    // Comportement attendu
                }

                client.stop()
            }
        } finally {
            server.stop(true)
        }

        // 4. Redémarrage propre sur le même port sans crash
        val restarted = buildServer()
        restarted.start()
        try {
            SshClient.setUpDefaultClient().use { client ->
                client.serverKeyVerifier = AcceptAllServerKeyVerifier.INSTANCE
                client.start()
                connectAndVerify(client, port, authorizedEdKey) { session ->
                    assertTrue(session.isAuthenticated)
                }
                client.stop()
            }
        } finally {
            restarted.stop(true)
        }
    }

    private fun connectAndVerify(
        client: SshClient,
        port: Int,
        identity: KeyPair,
        block: (org.apache.sshd.client.session.ClientSession) -> Unit
    ) {
        client.connect("android", "127.0.0.1", port).verify(5_000L).session.use { session ->
            session.addPublicKeyIdentity(identity)
            session.auth().verify(5_000L)
            block(session)
        }
    }

    private fun pickPortPreferring2222(): Int {
        return runCatching {
            ServerSocket(2222).use { 2222 }
        }.getOrElse {
            ServerSocket(0).use { it.localPort }
        }
    }
}
