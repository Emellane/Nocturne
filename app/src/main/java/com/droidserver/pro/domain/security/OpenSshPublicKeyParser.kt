// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.security

import org.apache.sshd.common.config.keys.AuthorizedKeyEntry
import org.apache.sshd.common.config.keys.KeyUtils
import org.apache.sshd.common.config.keys.PublicKeyEntryResolver
import org.apache.sshd.common.util.buffer.ByteArrayBuffer
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.PublicKey
import java.util.Base64

data class ParsedOpenSshPublicKey(
    val algorithm: String,
    val base64Blob: String,
    val rawBlob: ByteArray,
    val comment: String,
    val canonicalLine: String,
    val fingerprintSha256: String
)

/**
 * Parseur et vérificateur OpenSSH RFC 4253 / RFC 8709 indépendant d'Android (testable sur JVM).
 * Prend en charge ssh-ed25519, ssh-rsa, ecdsa-sha2-nistp256/384/521, clés SK et ssh-dss,
 * y compris en présence d'espaces insécables, de retours à la ligne PowerShell ou d'options OpenSSH.
 */
object OpenSshPublicKeyParser {

    const val MAX_PUBKEY_FILE_BYTES = 32 * 1024

    private val BASE64_TOKEN_REGEX = Regex("^[A-Za-z0-9+/=]+$")
    private val SUPPORTED_KEY_TYPES = listOf(
        "ssh-ed25519",
        "ssh-rsa",
        "ecdsa-sha2-nistp256",
        "ecdsa-sha2-nistp384",
        "ecdsa-sha2-nistp521",
        "sk-ssh-ed25519@openssh.com",
        "sk-ecdsa-sha2-nistp256@openssh.com",
        "ssh-dss"
    )

    /**
     * Lit intégralement un flux UTF-8 même si Android / SAF renvoie les octets en plusieurs blocs,
     * tout en bornant la taille maximale pour éviter un OOM sur un mauvais fichier sélectionné.
     */
    fun readBoundedUtf8(input: InputStream, maxBytes: Int = MAX_PUBKEY_FILE_BYTES): String {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val remaining = maxBytes - total
            val n = input.read(chunk, 0, minOf(chunk.size, remaining))
            if (n == -1) break
            if (n > 0) {
                out.write(chunk, 0, n)
                total += n
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun computeFingerprintSha256(rawBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawBlob)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    fun toOpenSshWireBlob(key: PublicKey): ByteArray {
        return ByteArrayBuffer().apply { putRawPublicKey(key) }.compactData
    }

    fun toOpenSshLine(key: PublicKey, comment: String = ""): String {
        val blob = toOpenSshWireBlob(key)
        val algo = extractAlgorithm(blob) ?: error("Algorithme de clé publique non pris en charge.")
        val b64 = Base64.getEncoder().encodeToString(blob)
        val cleanComment = comment.trim()
        return if (cleanComment.isNotEmpty()) "$algo $b64 $cleanComment" else "$algo $b64"
    }

    fun parse(rawInput: String): ParsedOpenSshPublicKey {
        val normalized = rawInput
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace('\u00A0', ' ')
            .replace('\u2007', ' ')
            .replace('\u202F', ' ')
            .replace('\t', ' ')
            .trim()

        if (normalized.isEmpty()) {
            error("Collez une clé publique OpenSSH (ex : ssh-ed25519 AAAA... mon-pc).")
        }

        if (normalized.contains("PRIVATE KEY")) {
            error("Vous avez collé une clé PRIVÉE ! Utilisez le fichier .pub (clé publique).")
        }

        // Ignore les lignes de commentaires (#...) si un fichier .pub en contient en tête
        val effectiveInput = normalized
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("\n")
            .trim()

        if (effectiveInput.isEmpty()) {
            error("Le fichier .pub ne contient aucune clé publique exploitable.")
        }

        val matchedPrefix = SUPPORTED_KEY_TYPES
            .mapNotNull { type ->
                val idx = effectiveInput.indexOf(type)
                if (idx >= 0) type to idx else null
            }
            .minByOrNull { it.second }
            ?: error("Préfixe OpenSSH manquant (attendu : ssh-ed25519, ssh-rsa ou ecdsa-sha2-...).")

        val algorithm = matchedPrefix.first
        val afterAlgo = effectiveInput.substring(matchedPrefix.second + algorithm.length).trim()
        if (afterAlgo.isEmpty()) {
            error("Données de clé manquantes après $algorithm.")
        }

        val tokens = afterAlgo.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            error("Données Base64 manquantes après $algorithm.")
        }

        var validBlob: ByteArray? = null
        var validB64 = ""
        var consumedTokens = 0

        val b64Candidate = StringBuilder()
        for (i in tokens.indices) {
            val token = tokens[i]
            if (!BASE64_TOKEN_REGEX.matches(token)) break
            b64Candidate.append(token)
            val candidateStr = b64Candidate.toString()
            val decoded = runCatching { Base64.getDecoder().decode(candidateStr) }.getOrNull()
            if (decoded != null && isValidSshWireBlob(decoded, algorithm)) {
                validBlob = decoded
                validB64 = candidateStr
                consumedTokens = i + 1
                break
            }
        }

        val finalBlob = validBlob
            ?: error("Clé Base64 invalide ou tronquée pour $algorithm. Vérifiez que toute la ligne du fichier .pub a bien été copiée.")

        val comment = tokens.drop(consumedTokens).joinToString(" ").trim()
        val canonical = if (comment.isNotEmpty()) "$algorithm $validB64 $comment" else "$algorithm $validB64"
        val fingerprint = computeFingerprintSha256(finalBlob)

        return ParsedOpenSshPublicKey(
            algorithm = algorithm,
            base64Blob = validB64,
            rawBlob = finalBlob,
            comment = comment,
            canonicalLine = canonical,
            fingerprintSha256 = fingerprint
        )
    }

    /**
     * Vérifie si une clé publique présentée lors du handshake SSH correspond à une ligne stockée,
     * via comparaison binaire RFC 4253 en temps constant (avec repli Apache MINA SSHD).
     */
    fun matches(storedCanonicalLine: String, incomingKey: PublicKey): Boolean {
        val incomingWireBlob = runCatching { toOpenSshWireBlob(incomingKey) }.getOrNull()
        if (incomingWireBlob != null) {
            val storedBlob = runCatching { parse(storedCanonicalLine).rawBlob }.getOrNull()
            if (storedBlob != null && MessageDigest.isEqual(storedBlob, incomingWireBlob)) {
                return true
            }
        }

        val parsedKey = runCatching {
            AuthorizedKeyEntry.parseAuthorizedKeyEntry(storedCanonicalLine)
                .resolvePublicKey(null, PublicKeyEntryResolver.IGNORING)
        }.getOrNull()
        return parsedKey != null && KeyUtils.compareKeys(parsedKey, incomingKey)
    }

    /**
     * Valide intégralement la structure binaire OpenSSH (RFC 4253 / RFC 5656 / RFC 8709) :
     * chaque champ est préfixé par un uint32 big-endian et la somme exacte doit égaler blob.size.
     */
    fun isValidSshWireBlob(blob: ByteArray, expectedAlgorithm: String): Boolean {
        if (blob.size < 8 + expectedAlgorithm.length) return false
        val expectedFields = when (expectedAlgorithm) {
            "ssh-ed25519" -> 2
            "ssh-rsa",
            "ecdsa-sha2-nistp256",
            "ecdsa-sha2-nistp384",
            "ecdsa-sha2-nistp521",
            "sk-ssh-ed25519@openssh.com" -> 3
            "sk-ecdsa-sha2-nistp256@openssh.com" -> 4
            "ssh-dss" -> 5
            else -> return false
        }

        var offset = 0
        var fieldIndex = 0
        while (fieldIndex < expectedFields) {
            if (offset + 4 > blob.size) return false
            val fieldLen = ByteBuffer.wrap(blob, offset, 4).order(ByteOrder.BIG_ENDIAN).int
            offset += 4
            if (fieldLen < 0 || offset + fieldLen > blob.size) return false

            when {
                fieldIndex == 0 -> {
                    val embeddedAlgo = String(blob, offset, fieldLen, Charsets.US_ASCII)
                    if (embeddedAlgo != expectedAlgorithm) return false
                }
                expectedAlgorithm == "ssh-ed25519" && fieldIndex == 1 && fieldLen != 32 -> return false
                expectedAlgorithm == "ssh-rsa" && fieldIndex == 2 && fieldLen < 128 -> return false
                expectedAlgorithm.startsWith("ecdsa-sha2-") && fieldIndex == 1 -> {
                    val expectedCurve = expectedAlgorithm.removePrefix("ecdsa-sha2-")
                    val embeddedCurve = String(blob, offset, fieldLen, Charsets.US_ASCII)
                    if (embeddedCurve != expectedCurve) return false
                }
                expectedAlgorithm.startsWith("ecdsa-sha2-") && fieldIndex == 2 && fieldLen < 33 -> return false
            }

            offset += fieldLen
            fieldIndex++
        }
        return offset == blob.size
    }

    private fun extractAlgorithm(blob: ByteArray): String? {
        if (blob.size < 4) return null
        val len = ByteBuffer.wrap(blob, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        if (len <= 0 || len > 64 || 4 + len > blob.size) return null
        return String(blob, 4, len, Charsets.US_ASCII)
    }
}
