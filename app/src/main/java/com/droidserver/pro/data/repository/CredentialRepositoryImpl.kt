// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.repository

import android.content.Context
import com.droidserver.pro.domain.model.SshAuthorizedKey
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.security.OpenSshPublicKeyParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gère les identifiants sans jamais stocker de mot de passe en clair.
 * Utilise PBKDF2-HMAC-SHA256 (120 000 itérations, sel 16 octets) stocké dans EncryptedSharedPreferences,
 * et délègue le parsing/vérification des clés publiques OpenSSH à OpenSshPublicKeyParser.
 */
@Singleton
class CredentialRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context
) : CredentialRepository {

    private val prefs = ServerConfigRepositoryImpl.createEncryptedPrefs(context, "droidserver_cred_prefs")
    private val keyWriteLock = Any()

    private val _usernameFlow = MutableStateFlow(
        prefs.getString(KEY_USERNAME, "android") ?: "android"
    )
    override val usernameFlow: StateFlow<String> = _usernameFlow.asStateFlow()

    private val _hasPasswordConfiguredFlow = MutableStateFlow(
        !prefs.getString(KEY_PASS_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_PASS_SALT, null).isNullOrBlank()
    )
    override val hasPasswordConfiguredFlow: StateFlow<Boolean> = _hasPasswordConfiguredFlow.asStateFlow()

    private val _authorizedKeysFlow = MutableStateFlow(loadAuthorizedKeys())
    override val authorizedKeysFlow: StateFlow<List<SshAuthorizedKey>> = _authorizedKeysFlow.asStateFlow()

    override suspend fun setUsername(username: String) {
        val clean = username.trim().ifBlank { "android" }
        prefs.edit().putString(KEY_USERNAME, clean).apply()
        _usernameFlow.value = clean
    }

    override suspend fun setPassword(rawPassword: CharArray) {
        require(rawPassword.size >= 8) { "Le mot de passe doit contenir au moins 8 caractères." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derivePbkdf2(rawPassword, salt)
        rawPassword.fill('\u0000')

        prefs.edit()
            .putString(KEY_PASS_SALT, Base64.getEncoder().encodeToString(salt))
            .putString(KEY_PASS_HASH, Base64.getEncoder().encodeToString(hash))
            .apply()
        _hasPasswordConfiguredFlow.value = true
    }

    override fun generateRandomPassword(length: Int): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*-_"
        val rng = SecureRandom()
        return buildString(length) {
            repeat(length.coerceIn(12, 32)) {
                append(alphabet[rng.nextInt(alphabet.length)])
            }
        }
    }

    override fun verifyPassword(username: String, password: CharArray): Boolean {
        val expectedUser = _usernameFlow.value
        val saltB64 = prefs.getString(KEY_PASS_SALT, null) ?: return false
        val hashB64 = prefs.getString(KEY_PASS_HASH, null) ?: return false
        if (username != expectedUser || password.isEmpty()) return false

        val salt = Base64.getDecoder().decode(saltB64)
        val expectedHash = Base64.getDecoder().decode(hashB64)
        val actualHash = derivePbkdf2(password, salt)
        return MessageDigest.isEqual(expectedHash, actualHash)
    }

    override suspend fun addAuthorizedKey(label: String, openSshPublicKey: String): Result<SshAuthorizedKey> {
        return runCatching {
            val parsed = OpenSshPublicKeyParser.parse(openSshPublicKey)

            synchronized(keyWriteLock) {
                val current = _authorizedKeysFlow.value
                if (current.any { it.fingerprintSha256 == parsed.fingerprintSha256 }) {
                    error("Cette clé SSH est déjà enregistrée (${parsed.fingerprintSha256}).")
                }

                val resolvedLabel = label.trim()
                    .ifBlank { parsed.comment.ifBlank { "Clé SSH (${parsed.algorithm})" } }

                val item = SshAuthorizedKey(
                    id = UUID.randomUUID().toString(),
                    label = resolvedLabel,
                    algorithm = parsed.algorithm,
                    fingerprintSha256 = parsed.fingerprintSha256,
                    publicKeyLine = parsed.canonicalLine,
                    addedAtMillis = System.currentTimeMillis()
                )
                val updated = current + item
                saveAuthorizedKeys(updated)
                _authorizedKeysFlow.value = updated
                item
            }
        }
    }

    override suspend fun removeAuthorizedKey(keyId: String) {
        synchronized(keyWriteLock) {
            val updated = _authorizedKeysFlow.value.filterNot { it.id == keyId }
            saveAuthorizedKeys(updated)
            _authorizedKeysFlow.value = updated
        }
    }

    override fun verifyPublicKey(username: String, key: PublicKey): Boolean {
        if (username != _usernameFlow.value) return false
        val entries = _authorizedKeysFlow.value
        if (entries.isEmpty()) return false

        return entries.any { stored ->
            OpenSshPublicKeyParser.matches(stored.publicKeyLine, key)
        }
    }

    private fun derivePbkdf2(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun loadAuthorizedKeys(): List<SshAuthorizedKey> {
        val json = prefs.getString(KEY_SSH_PUBKEYS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        SshAuthorizedKey(
                            id = obj.getString("id"),
                            label = obj.getString("label"),
                            algorithm = obj.getString("algorithm"),
                            fingerprintSha256 = obj.getString("fingerprint"),
                            publicKeyLine = obj.getString("line"),
                            addedAtMillis = obj.optLong("addedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAuthorizedKeys(keys: List<SshAuthorizedKey>) {
        val array = JSONArray()
        keys.forEach { k ->
            array.put(
                JSONObject().apply {
                    put("id", k.id)
                    put("label", k.label)
                    put("algorithm", k.algorithm)
                    put("fingerprint", k.fingerprintSha256)
                    put("line", k.publicKeyLine)
                    put("addedAt", k.addedAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_SSH_PUBKEYS, array.toString()).apply()
    }

    companion object {
        private const val KEY_USERNAME = "username"
        private const val KEY_PASS_SALT = "pass_salt"
        private const val KEY_PASS_HASH = "pass_hash"
        private const val KEY_SSH_PUBKEYS = "ssh_pubkeys"
        private const val PBKDF2_ITERATIONS = 120_000
    }
}
