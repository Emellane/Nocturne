// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.security

import net.i2p.crypto.eddsa.EdDSASecurityProvider
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.InputStream
import java.security.KeyPairGenerator
import java.security.Security
import java.security.spec.ECGenParameterSpec

class OpenSshPublicKeyParserTest {

    companion object {
        private const val SAMPLE_ED25519 =
            "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIJe6bu/tVGJb89TljuANhhWG++ptNoRJt0kFQ+KUemMr DESKTOP-8C0MK8O"
        private const val SAMPLE_ED25519_FP =
            "SHA256:h71IeOFjCg8GVO4+7sY3L8pi+ny5Ns1z4eHT4X0PlRg"

        @JvmStatic
        @BeforeClass
        fun registerProviders() {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
            if (Security.getProvider(EdDSASecurityProvider.PROVIDER_NAME) == null) {
                Security.addProvider(EdDSASecurityProvider())
            }
        }
    }

    @Test
    fun `reads complete pub file across fragmented Android stream chunks`() {
        val rawBytes = "$SAMPLE_ED25519\n".toByteArray(Charsets.UTF_8)
        val chunkedStream = object : InputStream() {
            private var offset = 0
            override fun read(): Int = if (offset < rawBytes.size) rawBytes[offset++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (offset >= rawBytes.size) return -1
                val toRead = minOf(5, len, rawBytes.size - offset)
                System.arraycopy(rawBytes, offset, b, off, toRead)
                offset += toRead
                return toRead
            }
        }

        val content = OpenSshPublicKeyParser.readBoundedUtf8(chunkedStream)
        val parsed = OpenSshPublicKeyParser.parse(content)
        assertEquals("ssh-ed25519", parsed.algorithm)
        assertEquals("DESKTOP-8C0MK8O", parsed.comment)
        assertEquals(SAMPLE_ED25519_FP, parsed.fingerprintSha256)
    }

    @Test
    fun `parses ed25519 with PowerShell line wraps, BOM and non-breaking spaces`() {
        val mangled = "\uFEFFssh-ed25519\u00A0AAAAC3NzaC1lZDI1NTE5AAAAIJe6bu/tVGJb89TljuANhhWG++ptNoRJt0kF\r\n" +
            "Q+KUemMr\tDESKTOP-8C0MK8O\n"
        val parsed = OpenSshPublicKeyParser.parse(mangled)
        assertEquals("ssh-ed25519", parsed.algorithm)
        assertEquals(SAMPLE_ED25519_FP, parsed.fingerprintSha256)
        assertEquals(SAMPLE_ED25519, parsed.canonicalLine)
    }

    @Test
    fun `parses and matches generated Ed25519, RSA and ECDSA P-256 keys`() {
        val edKp = KeyPairGenerator.getInstance("EdDSA", EdDSASecurityProvider.PROVIDER_NAME).generateKeyPair()
        val rsaKp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val ecKp = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val otherEdKp = KeyPairGenerator.getInstance("EdDSA", EdDSASecurityProvider.PROVIDER_NAME).generateKeyPair()

        val edParsed = OpenSshPublicKeyParser.parse(OpenSshPublicKeyParser.toOpenSshLine(edKp.public, "pc-ed"))
        val rsaParsed = OpenSshPublicKeyParser.parse(OpenSshPublicKeyParser.toOpenSshLine(rsaKp.public, "pc-rsa"))
        val ecParsed = OpenSshPublicKeyParser.parse(OpenSshPublicKeyParser.toOpenSshLine(ecKp.public, "pc-ec"))

        assertEquals("ssh-ed25519", edParsed.algorithm)
        assertEquals("ssh-rsa", rsaParsed.algorithm)
        assertEquals("ecdsa-sha2-nistp256", ecParsed.algorithm)

        val authorizedLines = listOf(edParsed.canonicalLine, rsaParsed.canonicalLine, ecParsed.canonicalLine)
        assertTrue(authorizedLines.any { OpenSshPublicKeyParser.matches(it, edKp.public) })
        assertTrue(authorizedLines.any { OpenSshPublicKeyParser.matches(it, rsaKp.public) })
        assertTrue(authorizedLines.any { OpenSshPublicKeyParser.matches(it, ecKp.public) })
        assertFalse(authorizedLines.any { OpenSshPublicKeyParser.matches(it, otherEdKp.public) })
    }

    @Test(expected = IllegalStateException::class)
    fun `rejects private key pasted by mistake`() {
        OpenSshPublicKeyParser.parse("-----BEGIN OPENSSH PRIVATE KEY-----\nabc\n-----END OPENSSH PRIVATE KEY-----")
    }

    @Test(expected = IllegalStateException::class)
    fun `rejects truncated base64 key`() {
        OpenSshPublicKeyParser.parse("ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIJe6bu/tVGJb")
    }

    @Test(expected = IllegalStateException::class)
    fun `rejects malformed key without valid algorithm prefix`() {
        OpenSshPublicKeyParser.parse("not-a-valid-ssh-key 12345")
    }
}
