// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.ftp

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import com.droidserver.pro.data.storage.FakeSafProvider
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.TransferDirection
import com.droidserver.pro.domain.model.TransferRecord
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files

/**
 * Tests JVM de la reprise FTP (commande REST) : l'écriture à un offset positif
 * doit se positionner dans le fichier existant sans jamais le tronquer.
 */
class SafFtpResumeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var provider: FakeSafProvider
    private lateinit var resolver: SafTreeResolver
    private var accessMode = AccessMode.READ_WRITE
    private val completed = mutableListOf<TransferRecord>()
    private val deltas = mutableListOf<Pair<Long, Boolean>>()

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentsContract::class)
        provider = FakeSafProvider()
        provider.installStaticMocks()
        resolver = SafTreeResolver(provider.context)
        provider.installQueryMock()
        provider.installStreamMocks()
        accessMode = AccessMode.READ_WRITE
        completed.clear()
        deltas.clear()
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `createOutputStream at positive offset resumes without truncating existing prefix`() {
        provider.addFile(provider.rootId, "upload.bin", "0123456789")
        val tempFile = tempFolder.newFile("upload.bin")
        Files.write(tempFile.toPath(), "0123456789".toByteArray())
        val owner = RandomAccessFile(tempFile, "rw")
        try {
            val pfd = stubPfd(owner)
            val file = newFtpFile("/upload.bin")

            file.createOutputStream(5L).use { out ->
                out.write("abc".toByteArray())
            }

            assertArrayEquals("01234abc89".toByteArray(), Files.readAllBytes(tempFile.toPath()))
            verify(atLeast = 1) { pfd.close() }
            val record = completed.single()
            assertEquals(ProtocolType.FTP, record.protocol)
            assertEquals(TransferDirection.UPLOAD, record.direction)
            assertEquals("upload.bin", record.fileName)
            assertEquals("/upload.bin", record.virtualPath)
            assertEquals(3L, record.bytesTransferred)
            assertTrue(record.success)
            assertEquals(3L, deltas.sumOf { it.first })
            assertTrue(deltas.all { it.second })
        } finally {
            runCatching { owner.close() }
        }
    }

    @Test
    fun `createOutputStream at zero offset truncates and rewrites the file`() {
        provider.addFile(provider.rootId, "upload.bin", "old-content")
        val file = newFtpFile("/upload.bin")

        file.createOutputStream(0L).use { out ->
            out.write("fresh".toByteArray())
        }

        assertEquals("fresh", content("/upload.bin"))
        val record = completed.single()
        assertEquals(5L, record.bytesTransferred)
        assertEquals(TransferDirection.UPLOAD, record.direction)
        assertTrue(record.success)
    }

    @Test
    fun `createOutputStream rejects negative offset and read-only access without touching the file`() {
        provider.addFile(provider.rootId, "upload.bin", "data")

        assertThrows(IOException::class.java) { newFtpFile("/upload.bin").createOutputStream(-1L) }
        assertEquals("data", content("/upload.bin"))

        accessMode = AccessMode.READ_ONLY
        assertThrows(IOException::class.java) { newFtpFile("/upload.bin").createOutputStream(0L) }
        assertEquals("data", content("/upload.bin"))
        assertTrue(completed.isEmpty())
    }

    private fun newFtpFile(path: String): SafFtpFile = SafFtpFile(
        virtualPath = path,
        username = "android",
        resolver = resolver,
        rootUriProvider = { ROOT },
        accessModeProvider = { accessMode },
        protocol = ProtocolType.FTP,
        onBytesDelta = { bytes, isUpload -> deltas.add(bytes to isUpload) },
        onTransferCompleted = { completed.add(it) }
    )

    private fun stubPfd(owner: RandomAccessFile): ParcelFileDescriptor {
        val pfd = mockk<ParcelFileDescriptor>()
        every { pfd.fileDescriptor } returns owner.fd
        every { pfd.close() } just Runs
        provider.stubOpenFileDescriptor(pfd)
        return pfd
    }

    private fun content(path: String): String? {
        val meta = resolver.resolveMeta(ROOT, path) ?: return null
        return provider.fileContents[meta.documentId]?.let { String(it) }
    }

    private companion object {
        const val ROOT = "content://com.example.documents/tree/root"
    }
}
