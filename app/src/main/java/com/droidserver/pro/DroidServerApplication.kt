// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro

import android.app.Application
import android.content.Context
import android.util.Log
import com.droidserver.pro.data.network.LocalNetworkMonitor
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import dagger.hilt.android.HiltAndroidApp
import net.i2p.crypto.eddsa.EdDSASecurityProvider
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory
import org.apache.sshd.common.util.OsUtils
import org.apache.sshd.common.util.io.PathUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.File
import java.security.Security
import javax.inject.Inject

@HiltAndroidApp
class DroidServerApplication : Application() {

    @Inject lateinit var networkMonitor: LocalNetworkMonitor
    @Inject lateinit var telemetryRepository: ServerTelemetryRepository

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // DOIT s'exécuter avant tout chargement de org.apache.sshd.server.ServerBuilder
        // (sinon ExceptionInInitializerError sur Android : user.home / user.name absents).
        configureAndroidSshEnvironment(base)
    }

    override fun onCreate() {
        super.onCreate()
        configureAndroidSshEnvironment(this)

        val initialIp = networkMonitor.getLocalIpv4Address()
        telemetryRepository.updateRuntimeState { it.copy(localIpAddress = initialIp) }
    }

    companion object {
        private const val TAG = "NocturneSshEnv"
        private const val SSH_USER = "android"

        @Volatile
        private var sshEnvConfigured = false

        @Volatile
        private var lastConfigError: Throwable? = null

        /**
         * Prépare l'environnement JVM Android pour Apache MINA SSHD 2.x.
         *
         * Sur Android, `user.home` et `user.name` sont vides. Or `ServerBuilder.<clinit>` instancie
         * `DefaultAuthorizedKeysAuthenticator.INSTANCE`, qui exige :
         *  - `OsUtils.getCurrentUser()` non vide (`user.name` ou `org.apache.sshd.currentUser`),
         *  - `PathUtils.getUserHomeFolder()` non nul (`user.home` ou résolveur dédié).
         * Sans cela, la JVM lève `ExceptionInInitializerError` au premier démarrage SFTP.
         *
         * Les étapes critiques ne sont jamais avalées silencieusement : en cas d'échec, la cause
         * réelle est journalisée et `sshEnvConfigured` reste `false` afin qu'un nouvel essai
         * (avec un message d'erreur exploitable dans l'UI) puisse avoir lieu au démarrage SFTP.
         */
        fun configureAndroidSshEnvironment(context: Context) {
            if (sshEnvConfigured) return
            synchronized(this) {
                if (sshEnvConfigured) return

                val appContext = context.applicationContext ?: context
                val baseDir = appContext.filesDir ?: appContext.cacheDir
                val sshHome = File(baseDir, "sshd-home").apply { mkdirs() }
                File(sshHome, ".ssh").mkdirs()
                val homePath = sshHome.toPath()

                // 1. Propriétés système lues par Apache MINA SSHD (plus fiable que "si vide" :
                //    certains constructeurs Android renvoient une valeur inutilisable).
                //    Le préfixe "org.apache.sshd." évite "java.", interdit à l'écriture sur Android.
                setPropertySafe("user.home", sshHome.absolutePath)
                setPropertySafe("user.name", SSH_USER)
                setPropertySafe(OsUtils.CURRENT_USER_OVERRIDE_PROP, SSH_USER)
                setPropertySafe(
                    "org.apache.sshd.common.io.IoServiceFactoryFactory",
                    Nio2ServiceFactoryFactory::class.java.name
                )

                // 2. Hooks natifs Apache MINA SSHD pour Android, AVANT toute initialisation de
                //    ServerBuilder / DefaultAuthorizedKeysAuthenticator / PathUtils.LazyDefault...
                try {
                    OsUtils.setAndroid(true)
                    OsUtils.setCurrentUser(SSH_USER)
                    PathUtils.setUserHomeFolderResolver { homePath }
                } catch (t: Throwable) {
                    lastConfigError = t
                    Log.e(TAG, "Hooks OsUtils/PathUtils en échec", t)
                    return
                }

                // 3. Remplace le fournisseur BC tronqué d'Android par BouncyCastle complet
                //    + EdDSA natif (clés Ed25519, certificats X.509, signatures SSH).
                installSecurityProviders()

                // 4. Vérifie immédiatement les prérequis critiques et pré-chauffe les classes
                //    fautives afin de faire remonter la vraie cause (et non un simple
                //    ExceptionInInitializerError sans détail) dans logcat.
                val preflightError = preflightSshEnvironment(homePath)
                if (preflightError != null) {
                    lastConfigError = preflightError
                    Log.e(TAG, "Prérequis SFTP non satisfaits : ${describe(preflightError)}", preflightError)
                    return
                }

                lastConfigError = null
                sshEnvConfigured = true
                Log.i(TAG, "Environnement SSHD prêt (home=${sshHome.absolutePath})")
            }
        }

        /**
         * Variante utilisée par [com.droidserver.pro.data.sftp.SftpServerEngine] : garantit que
         * l'environnement est prêt ou lève une erreur explicite contenant la cause réelle.
         */
        fun ensureAndroidSshEnvironment(context: Context) {
            configureAndroidSshEnvironment(context)
            if (!sshEnvConfigured) {
                throw IllegalStateException(
                    "Environnement SSHD Android non initialisé : ${lastConfigError?.let { describe(it) } ?: "cause inconnue"}",
                    lastConfigError
                )
            }
        }

        /** Pré-chauffe les classes dont l'échec d'initialisation statique casse tout le SFTP. */
        private fun preflightSshEnvironment(homePath: java.nio.file.Path): Throwable? {
            return try {
                // Déclenche PathUtils.<clinit> et vérifie le résolveur de home.
                val resolvedHome = PathUtils.getUserHomeFolder()
                require(resolvedHome != null) { "PathUtils.getUserHomeFolder() a renvoyé null" }
                require(homePath.toAbsolutePath().normalize() == resolvedHome.toAbsolutePath().normalize()) {
                    "Résolveur home incohérent : $resolvedHome"
                }
                // Déclenche ServerBuilder.<clinit> (chaîne DefaultAuthorizedKeysAuthenticator incluse).
                Class.forName(
                    "org.apache.sshd.server.ServerBuilder",
                    true,
                    DroidServerApplication::class.java.classLoader
                )
                null
            } catch (t: Throwable) {
                t
            }
        }

        private fun installSecurityProviders() {
            try {
                val currentBc = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
                // Sur Android, "BC" est un BouncyCastle allégé : on le retire pour installer le complet.
                if (currentBc != null && currentBc !is BouncyCastleProvider) {
                    Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
                }
                if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                    Security.addProvider(BouncyCastleProvider())
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Installation de BouncyCastle complet impossible", t)
            }
            try {
                if (Security.getProvider(EdDSASecurityProvider.PROVIDER_NAME) == null) {
                    Security.addProvider(EdDSASecurityProvider())
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Installation du fournisseur EdDSA impossible", t)
            }
        }

        private fun setPropertySafe(name: String, value: String) {
            try {
                System.setProperty(name, value)
            } catch (t: Throwable) {
                Log.w(TAG, "Impossible de définir la propriété $name", t)
            }
        }

        private fun describe(t: Throwable): String {
            val parts = mutableListOf<String>()
            var current: Throwable? = t
            var depth = 0
            while (current != null && depth < 4) {
                val msg = current.message?.trim().orEmpty()
                parts += current.javaClass.simpleName + if (msg.isEmpty()) "" else ": $msg"
                current = current.cause
                depth++
            }
            return parts.joinToString(" -> ")
        }
    }
}
