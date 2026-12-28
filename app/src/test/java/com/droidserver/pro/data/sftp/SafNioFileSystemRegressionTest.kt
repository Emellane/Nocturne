// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.sftp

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
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.AccessDeniedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystem
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.OpenOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Tests JVM de régression du système de fichiers NIO SAF (copie/déplacement,
 * options d'ouverture, nettoyage en cas d'échec, chemins et PathMatcher).
 */
class SafNioFileSystemRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var provider: FakeSafProvider
    private lateinit var resolver: SafTreeResolver
    private lateinit var fsProvider: SafNioFileSystemProvider
    private lateinit var fs: FileSystem
    private var accessMode = AccessMode.READ_WRITE
    private val completed = mutableListOf<TransferRecord>()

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
        fsProvider = SafNioFileSystemProvider(
            resolver = resolver,
            rootUriProvider = { ROOT },
            accessModeProvider = { accessMode },
            usernameProvider = { "android" },
            clientIp = "127.0.0.1",
            onBytesDelta = { _, _ -> },
            onTransferCompleted = { completed.add(it) }
        )
        fs = fsProvider.rootFileSystem()
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `copy refuses existing destination without REPLACE_EXISTING then replaces atomically`() {
        provider.addFile(provider.rootId, "source.txt", "new-content")
        provider.addFile(provider.rootId, "target.txt", "old-content")
        provider.addDoc(provider.rootId, "folder", isDirectory = true)
        val src = fs.getPath("/source.txt")
        val dst = fs.getPath("/target.txt")

        assertThrows(FileAlreadyExistsException::class.java) { fsProvider.copy(src, dst) }
        assertEquals("old-content", content("/target.txt"))
        assertThrows(FileAlreadyExistsException::class.java) {
            fsProvider.copy(src, fs.getPath("/folder"), StandardCopyOption.REPLACE_EXISTING)
        }

        fsProvider.copy(src, dst, StandardCopyOption.REPLACE_EXISTING)

        assertEquals("new-content", content("/source.txt"))
        assertEquals("new-content", content("/target.txt"))
        assertTrue(provider.docs.values.none { it.name.startsWith(".nocturne_copytmp_") })
        assertTrue(provider.docs.values.none { it.name.startsWith(".droidserver_bak_") })
    }

    @Test
    fun `copy directory recursively, replaces existing directory and rejects copy into itself`() {
        val dir = provider.addDoc(provider.rootId, "dir", isDirectory = true)
        provider.addFile(dir.id, "a.txt", "hello")
        val sub = provider.addDoc(dir.id, "sub", isDirectory = true)
        provider.addFile(sub.id, "b.txt", "world")
        // Créé avant tout listing pour rester visible dans le cache du faux fournisseur.
        val target = provider.addDoc(provider.rootId, "target", isDirectory = true)
        provider.addFile(target.id, "old.txt", "old")

        fsProvider.copy(fs.getPath("/dir"), fs.getPath("/copy"))

        assertEquals("hello", content("/copy/a.txt"))
        assertEquals("world", content("/copy/sub/b.txt"))
        assertEquals("hello", content("/dir/a.txt"))
        assertEquals(listOf("a.txt", "sub"), resolver.listChildrenMeta(ROOT, "/copy")!!.map { it.name }.sorted())

        assertThrows(IOException::class.java) { fsProvider.copy(fs.getPath("/dir"), fs.getPath("/dir/inner")) }
        assertNull(resolver.resolveMeta(ROOT, "/dir/inner"))

        assertThrows(FileAlreadyExistsException::class.java) {
            fsProvider.copy(fs.getPath("/dir"), fs.getPath("/target"))
        }
        assertEquals("old", content("/target/old.txt"))
        fsProvider.copy(fs.getPath("/dir"), fs.getPath("/target"), StandardCopyOption.REPLACE_EXISTING)
        assertEquals("hello", content("/target/a.txt"))
        assertEquals("world", content("/target/sub/b.txt"))
        assertNull(resolver.resolveMeta(ROOT, "/target/old.txt"))
        assertTrue(provider.docs.values.none { it.name.startsWith(".nocturne_copytmp_") })
        assertTrue(provider.docs.values.none { it.name.startsWith(".droidserver_bak_") })
    }

    @Test
    fun `relative and absolute paths, relativize and path matchers follow NIO contracts`() {
        val abs = fs.getPath("/Docs/2026/rapport.pdf")
        val rel = fs.getPath("Docs/2026/rapport.pdf")
        assertTrue(abs.isAbsolute)
        assertFalse(rel.isAbsolute)
        assertEquals("/Docs/2026/rapport.pdf", abs.toString())
        assertEquals("Docs/2026/rapport.pdf", rel.toString())
        assertEquals("/Docs/2026/rapport.pdf", fs.getPath("/Docs", "2026", "rapport.pdf").toString())

        val parent = fs.getPath("/Docs/2026")
        assertEquals("/Docs/2026/rapport.pdf", parent.resolve("rapport.pdf").toString())
        assertEquals("/Docs/2026/rapport.pdf", parent.resolve(fs.getPath("rapport.pdf")).toString())
        assertEquals("/Other/x.txt", parent.resolve(fs.getPath("/Other/x.txt")).toString())
        assertEquals("rapport.pdf", parent.relativize(abs).toString())
        assertEquals("../Photos/img.jpg", fs.getPath("/Docs/2026").relativize(fs.getPath("/Docs/Photos/img.jpg")).toString())
        assertThrows(IllegalArgumentException::class.java) {
            fs.getPath("/Docs").relativize(fs.getPath("Docs"))
        }
        assertEquals(abs, fs.getPath("/Docs/2026/rapport.pdf"))
        assertEquals(abs.hashCode(), fs.getPath("/Docs/2026/rapport.pdf").hashCode())

        val glob = fs.getPathMatcher("glob:*.txt")
        assertTrue(glob.matches(fs.getPath("note.txt")))
        assertFalse(glob.matches(fs.getPath("/note.txt")))
        assertFalse(glob.matches(fs.getPath("dir/note.txt")))
        assertTrue(fs.getPathMatcher("glob:**/*.zip").matches(fs.getPath("/a/b.zip")))
        assertTrue(fs.getPathMatcher("glob:*.{jpg,png}").matches(fs.getPath("photo.png")))
        assertTrue(fs.getPathMatcher("glob:file[0-9].txt").matches(fs.getPath("file3.txt")))
        assertFalse(fs.getPathMatcher("glob:file[0-9].txt").matches(fs.getPath("filea.txt")))
        assertTrue(fs.getPathMatcher("regex:.*\\.png").matches(fs.getPath("/a/b.png")))
        assertThrows(IllegalArgumentException::class.java) { fs.getPathMatcher("invalid") }
        assertThrows(UnsupportedOperationException::class.java) { fs.getPathMatcher("unknown:*.txt") }
    }

    @Test
    fun `newByteChannel validates options and cleans up a created file after open failure`() {
        provider.addFile(provider.rootId, "existing.txt", "keep")
        provider.addDoc(provider.rootId, "folder", isDirectory = true)

        assertThrows(NoSuchFileException::class.java) {
            fsProvider.newByteChannel(fs.getPath("/missing.txt"), mutableSetOf<OpenOption>(StandardOpenOption.READ))
        }
        assertThrows(FileAlreadyExistsException::class.java) {
            fsProvider.newByteChannel(
                fs.getPath("/existing.txt"),
                mutableSetOf<OpenOption>(StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW)
            )
        }
        assertThrows(IOException::class.java) {
            fsProvider.newByteChannel(fs.getPath("/folder"), mutableSetOf<OpenOption>(StandardOpenOption.WRITE))
        }

        accessMode = AccessMode.READ_ONLY
        assertThrows(AccessDeniedException::class.java) {
            fsProvider.newByteChannel(fs.getPath("/existing.txt"), mutableSetOf<OpenOption>(StandardOpenOption.WRITE))
        }
        accessMode = AccessMode.READ_WRITE

        provider.stubOpenFileDescriptorFailure()
        assertThrows(IOException::class.java) {
            fsProvider.newByteChannel(
                fs.getPath("/created-on-failure.txt"),
                mutableSetOf<OpenOption>(StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW)
            )
        }
        assertNull(resolver.resolveMeta(ROOT, "/created-on-failure.txt"))
        assertTrue(provider.docs.values.none { it.name == "created-on-failure.txt" })

        // Un échec d'ouverture ne doit jamais supprimer un fichier existant.
        assertThrows(IOException::class.java) {
            fsProvider.newByteChannel(fs.getPath("/existing.txt"), mutableSetOf<OpenOption>(StandardOpenOption.WRITE))
        }
        assertEquals("keep", content("/existing.txt"))
    }

    @Test
    fun `newByteChannel creates, writes a new file and reports an upload transfer`() {
        val tempFile = tempFolder.newFile("channel.bin")
        val owner = RandomAccessFile(tempFile, "rw")
        try {
            stubPfd(owner)
            val channel = fsProvider.newByteChannel(
                fs.getPath("/upload.bin"),
                mutableSetOf<OpenOption>(StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW)
            )
            val payload = "channel-payload".toByteArray()
            channel.write(ByteBuffer.wrap(payload))
            channel.close()

            assertFalse(channel.isOpen)
            assertArrayEquals(payload, Files.readAllBytes(tempFile.toPath()))
            val record = completed.single()
            assertEquals(ProtocolType.SFTP, record.protocol)
            assertEquals(TransferDirection.UPLOAD, record.direction)
            assertEquals(payload.size.toLong(), record.bytesTransferred)
            assertTrue(record.success)
            assertEquals(payload.size.toLong(), resolver.resolveMeta(ROOT, "/upload.bin")!!.sizeBytes)
        } finally {
            runCatching { owner.close() }
        }
    }

    private fun stubPfd(owner: RandomAccessFile) {
        val pfd = mockk<ParcelFileDescriptor>()
        every { pfd.fileDescriptor } returns owner.fd
        every { pfd.close() } just Runs
        provider.stubOpenFileDescriptor(pfd)
    }

    private fun content(path: String): String? {
        val meta = resolver.resolveMeta(ROOT, path) ?: return null
        return provider.fileContents[meta.documentId]?.let { String(it) }
    }

    private companion object {
        const val ROOT = "content://com.example.documents/tree/root"
    }
}
