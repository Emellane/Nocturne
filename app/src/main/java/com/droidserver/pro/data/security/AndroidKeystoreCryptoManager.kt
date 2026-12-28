// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.droidserver.pro.domain.security.OpenSshPublicKeyParser
import dagger.hilt.android.qualifiers.ApplicationContext
import org.apache.sshd.common.keyprovider.AbstractKeyPairProvider
import org.apache.sshd.common.session.SessionContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gère la génération, le chiffrement via Android Keystore (AES-256-GCM)
 * et le chargement des clés d'hôte SSH ainsi que du certificat TLS pour FTPS.
 */
@Singleton
class AndroidKeystoreCryptoManager @Inject constructor(
    @ApplicationContext private val context: Context
) : AbstractKeyPairProvider() {

    private val masterAlias = "DroidServerPro_HostWrappingKey"
    private val hostKeyFile = File(context.filesDir, "sftp_host_rsa.enc")
    private val tlsKeystoreFile = File(context.filesDir, "ftps_tls_cert.p12")

    @Volatile
    private var cachedHostKeyPair: KeyPair? = null

    @Synchronized
    fun getOrCreateHostKeyPair(): KeyPair {
        cachedHostKeyPair?.let { return it }

        if (hostKeyFile.exists()) {
            val loaded = runCatching { loadEncryptedHostKeyPair() }.getOrNull()
            if (loaded != null) {
                cachedHostKeyPair = loaded
                return loaded
            }
        }

        val pair = generateHostKeyPair()
        saveEncryptedHostKeyPair(pair)
        cachedHostKeyPair = pair
        return pair
    }

    private fun generateHostKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(3072, SecureRandom())
        return kpg.generateKeyPair()
    }

    fun getHostKeyFingerprintSha256(): String {
        val wireBlob = OpenSshPublicKeyParser.toOpenSshWireBlob(getOrCreateHostKeyPair().public)
        return OpenSshPublicKeyParser.computeFingerprintSha256(wireBlob)
    }

    @Synchronized
    fun regenerateHostKeyPair(): String {
        // Génère et persiste la nouvelle paire avant de remplacer le cache : un échec
        // d'écriture laisse l'ancienne clé intacte au lieu de retourner silencieusement
        // l'ancienne clé comme si la régénération avait réussi.
        val pair = generateHostKeyPair()
        saveEncryptedHostKeyPair(pair)
        cachedHostKeyPair = pair
        return getHostKeyFingerprintSha256()
    }

    override fun loadKeys(session: SessionContext?): Iterable<KeyPair> {
        return listOf(getOrCreateHostKeyPair())
    }

    /**
     * Génère ou charge un KeyStore PKCS#12 protégé par un mot de passe aléatoire chiffré
     * par Android Keystore pour le serveur FTPS.
     */
    @Synchronized
    fun getOrCreateTlsKeyStore(localIp: String): Pair<File, CharArray> {
        val passFile = File(context.filesDir, "ftps_ks_pass.enc")
        if (tlsKeystoreFile.exists() && passFile.exists()) {
            val pass = runCatching {
                decryptBytes(passFile.readBytes()).decodeToString().toCharArray()
            }.getOrNull()
            if (pass != null) {
                if (isUsableTlsKeyStore(tlsKeystoreFile, pass)) {
                    return tlsKeystoreFile to pass
                }
                pass.fill('\u0000')
            }
        }

        val randomPass = ByteArray(24).also { SecureRandom().nextBytes(it) }
            .let { Base64.getEncoder().encodeToString(it) }
        val passwordChars = randomPass.toCharArray()

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val kp = kpg.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24 * 60 * 60 * 1000L)
        val notAfter = Date(now + 3650L * 24 * 60 * 60 * 1000L)
        val subject = X500Name("CN=Nocturne ($localIp), O=Nocturne, C=FR")
        val serial = BigInteger(64, SecureRandom())

        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            kp.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(kp.private)
        val cert = JcaX509CertificateConverter().getCertificate(certBuilder.build(signer))

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry("droidserver_ftps", kp.private, passwordChars, arrayOf(cert))

        val ksBytes = java.io.ByteArrayOutputStream().use { buffer ->
            ks.store(buffer, passwordChars)
            buffer.toByteArray()
        }
        writeFileAtomically(tlsKeystoreFile, ksBytes)
        writeFileAtomically(passFile, encryptBytes(randomPass.encodeToByteArray()))
        return tlsKeystoreFile to passwordChars
    }

    private fun isUsableTlsKeyStore(ksFile: File, password: CharArray): Boolean = runCatching {
        val ks = KeyStore.getInstance("PKCS12")
        FileInputStream(ksFile).use { ks.load(it, password) }
        val key = ks.getKey(TLS_KEY_ALIAS, password)
        val cert = ks.getCertificate(TLS_KEY_ALIAS) as? java.security.cert.X509Certificate
            ?: return@runCatching false
        val now = System.currentTimeMillis()
        key != null && now + 24L * 60 * 60 * 1000 <= cert.notAfter.time
    }.getOrDefault(false)

    private fun saveEncryptedHostKeyPair(pair: KeyPair) {
        val pubBytes = pair.public.encoded
        val privBytes = pair.private.encoded
        val payload = buildBytePayload(pubBytes, privBytes)
        writeFileAtomically(hostKeyFile, encryptBytes(payload))
    }

    private fun writeFileAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: throw IOException("Dossier parent introuvable pour ${target.name}")
        if (!parent.exists() && !parent.mkdirs() && !parent.exists()) {
            throw IOException("Impossible de créer le dossier ${parent.absolutePath}")
        }
        val temp = File(parent, ".${target.name}.tmp")
        try {
            FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            if (!temp.renameTo(target)) {
                // Certains systèmes de fichiers refusent renameTo si la cible existe.
                if (target.exists() && !target.delete()) {
                    throw IOException("Impossible de remplacer ${target.name}")
                }
                if (!temp.renameTo(target)) {
                    throw IOException("Impossible d'écrire ${target.name}")
                }
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun loadEncryptedHostKeyPair(): KeyPair {
        val raw = decryptBytes(hostKeyFile.readBytes())
        val (pubBytes, privBytes) = splitBytePayload(raw)
        val kf = KeyFactory.getInstance("RSA")
        val pub = kf.generatePublic(X509EncodedKeySpec(pubBytes))
        val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
        return KeyPair(pub, priv)
    }

    private fun getOrCreateWrappingKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(masterAlias, null) as? SecretKey
        if (existing != null) return existing

        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            masterAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        kg.init(spec)
        return kg.generateKey()
    }

    private fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateWrappingKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain)
        return byteArrayOf(iv.size.toByte()) + iv + ciphertext
    }

    private fun decryptBytes(blob: ByteArray): ByteArray {
        if (blob.size < 2) throw IOException("Blob chiffré trop court")
        val ivLen = blob[0].toInt() and 0xFF
        if (ivLen < 1 || ivLen > 32 || 1 + ivLen >= blob.size) {
            throw IOException("Longueur d'IV invalide : $ivLen")
        }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ciphertext = blob.copyOfRange(1 + ivLen, blob.size)
        if (ciphertext.size < 16) throw IOException("Texte chiffré trop court")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateWrappingKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun buildBytePayload(a: ByteArray, b: ByteArray): ByteArray {
        val len = a.size
        val header = byteArrayOf(
            ((len ushr 24) and 0xFF).toByte(),
            ((len ushr 16) and 0xFF).toByte(),
            ((len ushr 8) and 0xFF).toByte(),
            (len and 0xFF).toByte()
        )
        return header + a + b
    }

    private fun splitBytePayload(data: ByteArray): Pair<ByteArray, ByteArray> {
        if (data.size < 4) throw IOException("Payload trop court")
        val len = ((data[0].toLong() and 0xFF) shl 24) or
            ((data[1].toLong() and 0xFF) shl 16) or
            ((data[2].toLong() and 0xFF) shl 8) or
            (data[3].toLong() and 0xFF)
        if (len > data.size - 4L) throw IOException("Longueur de payload invalide : $len")
        val a = data.copyOfRange(4, 4 + len.toInt())
        val b = data.copyOfRange(4 + len.toInt(), data.size)
        return a to b
    }

    private companion object {
        const val TLS_KEY_ALIAS = "droidserver_ftps"
    }
}
