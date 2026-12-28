// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.storage

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files

/**
 * Tests JVM des mises à jour incrémentales du cache SAF, avec un faux fournisseur
 * DocumentsProvider en mémoire (MockK). Les opérations ContentResolver et les
 * méthodes statiques DocumentsContract sont simulées ; aucun appareil n'est requis.
 */
class SafCacheIncrementalTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var provider: FakeSafProvider
    private lateinit var resolver: SafTreeResolver

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentsContract::class)
        provider = FakeSafProvider()
        provider.installStaticMocks()
        resolver = SafTreeResolver(provider.context)
        provider.installQueryMock()
        provider.installStreamMocks()
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `createOrOpenFileForWrite patches parent listing without relisting provider`() {
        val before = resolver.listChildrenMeta(ROOT, "/")
        assertEquals(emptyList<SafDocumentMeta>(), before)
        val seedQueries = provider.queryLog.toList()
        provider.resetLog()

        val created = resolver.createOrOpenFileForWrite(ROOT, "/note.txt", "text/plain")
        assertTrue(created != null)
        assertEquals("/note.txt", created!!.virtualPath)
        assertEquals("note.txt", created.name)
        assertEquals("text/plain", created.mimeType)
        assertFalse(created.isDirectory)

        // Une seule requête ciblée sur le document créé ; aucun re-listing du dossier.
        assertEquals(listOf("doc:${created.documentId}"), provider.queryLog)
        assertTrue(seedQueries.contains("list:${provider.rootId}"))

        val listedAfterCreate = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf("note.txt"), listedAfterCreate.map { it.name })
        assertEquals(created.documentId, listedAfterCreate.single().documentId)
        assertEquals(created.uri, listedAfterCreate.single().uri)
        assertEquals(listOf("doc:${created.documentId}"), provider.queryLog)

        val resolved = resolver.resolveMeta(ROOT, "/note.txt")!!
        assertEquals(created.documentId, resolved.documentId)
        assertEquals(listOf("doc:${created.documentId}"), provider.queryLog)
    }

    @Test
    fun `createDirectory patches parent and preserves existing entries`() {
        resolver.listChildrenMeta(ROOT, "/")
        val existing = provider.addDoc(provider.rootId, "existing.txt", isDirectory = false, size = 12L)
        // Force un listing frais pour que le dossier existant soit dans le cache.
        resolver.listChildrenMeta(ROOT, "/", forceRefresh = true)
        provider.resetLog()

        val created = resolver.createDirectory(ROOT, "/Photos")
        assertTrue(created != null)
        assertTrue(created!!.isDirectory)
        assertEquals(listOf("doc:${created.documentId}"), provider.queryLog)

        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(setOf("existing.txt", "Photos"), listing.map { it.name }.toSet())
        assertEquals(existing.id, listing.first { it.name == "existing.txt" }.documentId)
        assertEquals(created.documentId, listing.first { it.name == "Photos" }.documentId)
        assertEquals(listOf("doc:${created.documentId}"), provider.queryLog)
    }

    @Test
    fun `refreshMetaAfterWrite updates size and parent listing with one targeted query`() {
        val file = provider.addDoc(provider.rootId, "upload.bin", isDirectory = false, size = 10L)
        assertEquals(10L, resolver.listChildrenMeta(ROOT, "/")!!.single().sizeBytes)
        provider.resetLog()

        provider.updateDoc(file.id, size = 4096L)
        val refreshed = resolver.refreshMetaAfterWrite(ROOT, "/upload.bin")!!
        assertEquals(4096L, refreshed.sizeBytes)
        assertEquals(listOf("doc:${file.id}"), provider.queryLog)

        val cachedListing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(4096L, cachedListing.single().sizeBytes)
        assertEquals(4096L, resolver.resolveMeta(ROOT, "/upload.bin")!!.sizeBytes)
        assertEquals(listOf("doc:${file.id}"), provider.queryLog)
    }

    @Test
    fun `refreshMetaAfterWrite failure invalidates cache and forces a fresh listing`() {
        val file = provider.addDoc(provider.rootId, "upload.bin", isDirectory = false, size = 10L)
        val seeded = resolver.resolveMeta(ROOT, "/upload.bin")!!
        provider.resetLog()

        // Le document disparaît côté fournisseur : la relecture ciblée échoue.
        provider.removeDoc(file.id)
        assertNull(resolver.refreshMetaAfterWrite(ROOT, "/upload.bin", seeded))

        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertTrue(listing.isEmpty())
        assertTrue(provider.queryLog.any { it == "list:${provider.rootId}" })
    }

    @Test
    fun `delete removes file and parent entry without provider relisting`() {
        val keep = provider.addDoc(provider.rootId, "keep.txt", isDirectory = false, size = 5L)
        val remove = provider.addDoc(provider.rootId, "remove.txt", isDirectory = false, size = 8L)
        assertEquals(2, resolver.listChildrenMeta(ROOT, "/")!!.size)
        provider.resetLog()

        assertTrue(resolver.delete(ROOT, "/remove.txt"))
        assertEquals(emptyList<String>(), provider.queryLog)

        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf(keep.id), listing.map { it.documentId })
        assertNull(resolver.resolveMeta(ROOT, "/remove.txt"))
        assertNull(provider.docs[remove.id])
        assertEquals(emptyList<String>(), provider.queryLog)
    }

    @Test
    fun `delete of directory evicts cached descendants and parent entry incrementally`() {
        val dir = provider.addDoc(provider.rootId, "Photos", isDirectory = true)
        provider.addDoc(dir.id, "a.jpg", isDirectory = false, size = 64L)
        val keep = provider.addDoc(provider.rootId, "keep.txt", isDirectory = false, size = 5L)

        resolver.listChildrenMeta(ROOT, "/")
        assertTrue(resolver.resolveMeta(ROOT, "/Photos/a.jpg") != null)
        provider.resetLog()

        assertTrue(resolver.delete(ROOT, "/Photos"))
        assertEquals(emptyList<String>(), provider.queryLog)

        assertNull(resolver.resolveMeta(ROOT, "/Photos/a.jpg"))
        assertNull(resolver.resolveMeta(ROOT, "/Photos"))
        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf(keep.id), listing.map { it.documentId })
        assertEquals(emptyList<String>(), provider.queryLog)
        assertTrue(provider.docs.values.none { it.name == "a.jpg" || it.name == "Photos" })
    }

    @Test
    fun `rename in same folder patches listing and removes stale source entry using returned URIs`() {
        val file = provider.addDoc(provider.rootId, "old.txt", isDirectory = false, size = 128L)
        assertEquals(file.id, resolver.listChildrenMeta(ROOT, "/")!!.single().documentId)
        provider.resetLog()

        assertTrue(resolver.renameOrMove(ROOT, "/old.txt", "/new.txt"))
        val renamed = provider.docs.values.single { it.name == "new.txt" }
        assertTrue("le faux fournisseur change l'identifiant au renommage", renamed.id != file.id)
        assertEquals(listOf("doc:${renamed.id}"), provider.queryLog)

        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf("new.txt"), listing.map { it.name })
        assertEquals(renamed.id, listing.single().documentId)
        assertNull(resolver.resolveMeta(ROOT, "/old.txt"))
        assertEquals(128L, resolver.resolveMeta(ROOT, "/new.txt")!!.sizeBytes)
        assertEquals(listOf("doc:${renamed.id}"), provider.queryLog)
    }

    @Test
    fun `rename of directory evicts cached descendants incrementally`() {
        val dir = provider.addDoc(provider.rootId, "dir", isDirectory = true)
        provider.addDoc(dir.id, "child.txt", isDirectory = false, size = 32L)
        resolver.listChildrenMeta(ROOT, "/")
        assertTrue(resolver.resolveMeta(ROOT, "/dir/child.txt") != null)
        provider.resetLog()

        assertTrue(resolver.renameOrMove(ROOT, "/dir", "/renamed"))
        assertNull(resolver.resolveMeta(ROOT, "/dir/child.txt"))
        assertNull(resolver.resolveMeta(ROOT, "/dir"))
        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf("renamed"), listing.map { it.name })
        assertTrue(listing.single().isDirectory)
        // Seule la requête ciblée sur le document renommé a eu lieu.
        assertEquals(1, provider.queryLog.size)
        assertTrue(provider.queryLog.single().startsWith("doc:"))
    }

    @Test
    fun `rename replacing an existing target uses backup and patches both entries without relisting`() {
        val src = provider.addDoc(provider.rootId, "old.txt", isDirectory = false, size = 10L)
        val dst = provider.addDoc(provider.rootId, "target.txt", isDirectory = false, size = 20L)
        assertEquals(2, resolver.listChildrenMeta(ROOT, "/")!!.size)
        provider.resetLog()

        assertTrue(resolver.renameOrMove(ROOT, "/old.txt", "/target.txt"))
        val finalDoc = provider.docs.values.single { it.name == "target.txt" }
        assertTrue(finalDoc.id != src.id && finalDoc.id != dst.id)
        assertTrue(provider.docs.values.none { it.name.startsWith(".droidserver_bak_") })
        assertEquals(listOf("doc:${finalDoc.id}"), provider.queryLog)

        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf("target.txt"), listing.map { it.name })
        assertEquals(finalDoc.id, listing.single().documentId)
        assertEquals(10L, listing.single().sizeBytes)
        assertNull(resolver.resolveMeta(ROOT, "/old.txt"))
        assertEquals(listOf("doc:${finalDoc.id}"), provider.queryLog)
    }

    @Test
    fun `failed source rename restores backup metadata with fresh URI without relisting`() {
        val src = provider.addDoc(provider.rootId, "old.txt", isDirectory = false, size = 10L)
        val dst = provider.addDoc(provider.rootId, "target.txt", isDirectory = false, size = 20L)
        assertEquals(2, resolver.listChildrenMeta(ROOT, "/")!!.size)
        provider.resetLog()
        provider.failRename = { doc, newName -> doc.name == "old.txt" && newName == "target.txt" }

        assertFalse(resolver.renameOrMove(ROOT, "/old.txt", "/target.txt"))
        val restored = provider.docs.values.single { it.name == "target.txt" }
        assertTrue("la cible restaurée reçoit un nouvel identifiant", restored.id != dst.id)
        assertEquals(listOf("doc:${restored.id}"), provider.queryLog)

        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(setOf("old.txt", "target.txt"), listing.map { it.name }.toSet())
        val cachedTarget = listing.single { it.name == "target.txt" }
        assertEquals(restored.id, cachedTarget.documentId)
        assertEquals(restored.size, cachedTarget.sizeBytes)
        assertEquals(src.id, resolver.resolveMeta(ROOT, "/old.txt")!!.documentId)
        assertTrue(provider.docs.values.none { it.name.startsWith(".droidserver_bak_") })
        assertEquals(listOf("doc:${restored.id}"), provider.queryLog)
    }

    @Test
    fun `cross-folder move with rename patches both parent listings with one targeted query`() {
        val srcDir = provider.addDoc(provider.rootId, "in", isDirectory = true)
        val dstDir = provider.addDoc(provider.rootId, "out", isDirectory = true)
        val srcFile = provider.addDoc(srcDir.id, "report.txt", isDirectory = false, size = 77L)
        resolver.listChildrenMeta(ROOT, "/")
        assertEquals(listOf(srcFile.id), resolver.listChildrenMeta(ROOT, "/in")!!.map { it.documentId })
        assertTrue(resolver.listChildrenMeta(ROOT, "/out")!!.isEmpty())
        provider.resetLog()

        assertTrue(resolver.renameOrMove(ROOT, "/in/report.txt", "/out/archive.txt"))
        val finalDoc = provider.docs.values.single { it.name == "archive.txt" }
        assertTrue(finalDoc.id != srcFile.id)
        assertEquals(listOf("doc:${finalDoc.id}"), provider.queryLog)

        assertTrue(resolver.listChildrenMeta(ROOT, "/in")!!.isEmpty())
        val outListing = resolver.listChildrenMeta(ROOT, "/out")!!
        assertEquals(listOf("archive.txt"), outListing.map { it.name })
        assertEquals(finalDoc.id, outListing.single().documentId)
        assertEquals(77L, outListing.single().sizeBytes)
        assertNull(resolver.resolveMeta(ROOT, "/in/report.txt"))
        assertEquals(finalDoc.id, resolver.resolveMeta(ROOT, "/out/archive.txt")!!.documentId)
        assertEquals(listOf("doc:${finalDoc.id}"), provider.queryLog)
        assertTrue(provider.docs[srcDir.id] != null && provider.docs[dstDir.id] != null)
    }

    @Test
    fun `rename falls back to targeted invalidation when renamed metadata cannot be read`() {
        val file = provider.addDoc(provider.rootId, "old.txt", isDirectory = false, size = 15L)
        resolver.listChildrenMeta(ROOT, "/")
        provider.resetLog()
        provider.hiddenDocumentQueries += "new.txt"

        assertTrue(resolver.renameOrMove(ROOT, "/old.txt", "/new.txt"))
        val renamed = provider.docs.values.single { it.name == "new.txt" }
        assertEquals(listOf("doc:${renamed.id}"), provider.queryLog)
        assertNull(resolver.resolveMeta(ROOT, "/old.txt"))

        // Le cache parent a été invalidé : le listing suivant interroge le fournisseur.
        provider.hiddenDocumentQueries.clear()
        val listing = resolver.listChildrenMeta(ROOT, "/")!!
        assertEquals(listOf("new.txt"), listing.map { it.name })
        val fresh = provider.queryLog.drop(1)
        assertEquals(listOf("list:${provider.rootId}"), fresh)
    }

    @Test
    fun `seekable channel close patches final size into meta and parent listing without queries`() {
        provider.addDoc(provider.rootId, "upload.bin", isDirectory = false, size = 0L)
        val seeded = resolver.listChildrenMeta(ROOT, "/")!!.single()
        provider.resetLog()

        val tempFile = tempFolder.newFile("upload.bin")
        val owner = RandomAccessFile(tempFile, "rw")
        try {
            val pfd = mockk<ParcelFileDescriptor>()
            every { pfd.fileDescriptor } returns owner.fd
            every { pfd.close() } just Runs
            provider.stubOpenFileDescriptor(pfd)

            val payload = "hello incremental cache".toByteArray()
            val closed = mutableListOf<Pair<Long, Long>>()
            val channel = resolver.openSeekableChannel(
                rootUriString = ROOT,
                meta = seeded,
                readable = true,
                writable = true,
                truncate = false,
                append = false,
                onBytesDelta = { _, _ -> },
                onClosed = { totalRead, totalWritten -> closed.add(totalRead to totalWritten) }
            )
            channel.write(ByteBuffer.wrap(payload))
            channel.close()

            assertFalse(channel.isOpen)
            assertEquals(listOf(0L to payload.size.toLong()), closed)
            assertArrayEquals(payload, Files.readAllBytes(tempFile.toPath()))
            verify { pfd.close() }

            val cached = resolver.resolveMeta(ROOT, "/upload.bin")!!
            assertEquals(payload.size.toLong(), cached.sizeBytes)
            assertTrue(cached.lastModifiedMillis > seeded.lastModifiedMillis)
            val listing = resolver.listChildrenMeta(ROOT, "/")!!
            assertEquals(payload.size.toLong(), listing.single().sizeBytes)
            // Aucune requête fournisseur : ni à la fermeture, ni pour relire le cache.
            assertEquals(emptyList<String>(), provider.queryLog)
        } finally {
            runCatching { owner.close() }
        }
    }

    @Test
    fun `cross-folder rename failure rolls back move and restores existing destination`() {
        val srcDir = provider.addDoc(provider.rootId, "in", isDirectory = true)
        val dstDir = provider.addDoc(provider.rootId, "out", isDirectory = true)
        val src = provider.addFile(srcDir.id, "report.txt", "source-content")
        val dst = provider.addFile(dstDir.id, "archive.txt", "destination-content")
        resolver.listChildrenMeta(ROOT, "/")
        assertEquals("source-content", String(provider.fileContents[resolver.resolveMeta(ROOT, "/in/report.txt")!!.documentId]!!))
        assertEquals("destination-content", String(provider.fileContents[resolver.resolveMeta(ROOT, "/out/archive.txt")!!.documentId]!!))
        provider.failRename = { doc, newName -> doc.name == "report.txt" && newName == "archive.txt" }

        assertFalse(resolver.renameOrMove(ROOT, "/in/report.txt", "/out/archive.txt"))

        val finalSrc = resolver.resolveMeta(ROOT, "/in/report.txt")
        val finalDst = resolver.resolveMeta(ROOT, "/out/archive.txt")
        assertTrue(finalSrc != null && finalDst != null)
        assertEquals("source-content", String(provider.fileContents[finalSrc!!.documentId]!!))
        assertEquals("destination-content", String(provider.fileContents[finalDst!!.documentId]!!))
        assertNull(resolver.resolveMeta(ROOT, "/out/report.txt"))
        assertTrue(provider.docs.values.none { it.name.startsWith(".droidserver_bak_") || it.name.startsWith(".droidserver_tmp_") })
        assertEquals(listOf("report.txt"), resolver.listChildrenMeta(ROOT, "/in")!!.map { it.name })
        assertEquals(listOf("archive.txt"), resolver.listChildrenMeta(ROOT, "/out")!!.map { it.name })
        assertTrue(src.id != finalSrc.documentId && dst.id != finalDst.documentId)
    }

    @Test
    fun `cross-folder move fallback copies through temp file then replaces destination`() {
        val srcDir = provider.addDoc(provider.rootId, "in", isDirectory = true)
        val dstDir = provider.addDoc(provider.rootId, "out", isDirectory = true)
        provider.addFile(srcDir.id, "photo.jpg", "new-bytes")
        provider.addFile(dstDir.id, "cover.jpg", "old-bytes")
        provider.failMove = { _, _, _ -> true }

        assertTrue(resolver.renameOrMove(ROOT, "/in/photo.jpg", "/out/cover.jpg"))

        val finalDst = resolver.resolveMeta(ROOT, "/out/cover.jpg")
        assertTrue(finalDst != null)
        assertEquals("new-bytes", String(provider.fileContents[finalDst!!.documentId]!!))
        assertNull(resolver.resolveMeta(ROOT, "/in/photo.jpg"))
        assertTrue(provider.docs.values.none {
            it.name.startsWith(".droidserver_bak_") || it.name.startsWith(".droidserver_tmp_")
        })
        assertTrue(provider.docs.values.none { it.name == "photo.jpg" })
        assertEquals(listOf("cover.jpg"), resolver.listChildrenMeta(ROOT, "/out")!!.map { it.name })
    }

    @Test
    fun `cross-folder move fallback failure preserves existing destination and source`() {
        val srcDir = provider.addDoc(provider.rootId, "in", isDirectory = true)
        val dstDir = provider.addDoc(provider.rootId, "out", isDirectory = true)
        val src = provider.addFile(srcDir.id, "photo.jpg", "new-bytes")
        provider.addFile(dstDir.id, "cover.jpg", "old-bytes")
        provider.failMove = { _, _, _ -> true }
        provider.unreadableDocIds += src.id

        assertFalse(resolver.renameOrMove(ROOT, "/in/photo.jpg", "/out/cover.jpg"))

        val keptSrc = resolver.resolveMeta(ROOT, "/in/photo.jpg")
        val keptDst = resolver.resolveMeta(ROOT, "/out/cover.jpg")
        assertTrue(keptSrc != null && keptDst != null)
        assertEquals("new-bytes", String(provider.fileContents[keptSrc!!.documentId]!!))
        assertEquals("old-bytes", String(provider.fileContents[keptDst!!.documentId]!!))
        assertTrue(provider.docs.values.none {
            it.name.startsWith(".droidserver_bak_") || it.name.startsWith(".droidserver_tmp_")
        })
        assertEquals(listOf("photo.jpg"), resolver.listChildrenMeta(ROOT, "/in")!!.map { it.name })
        assertEquals(listOf("cover.jpg"), resolver.listChildrenMeta(ROOT, "/out")!!.map { it.name })
    }

    private companion object {
        const val ROOT = "content://com.example.documents/tree/root"
    }
}

internal class FakeSafProvider {
    data class Doc(
        val id: String,
        val parentId: String?,
        val name: String,
        val mime: String,
        val size: Long,
        val lastModified: Long,
        val flags: Int
    )

    val context: Context = mockk()
    private val contentResolver: ContentResolver = mockk()
    private val treeUri: Uri = mockk(relaxed = true)
    val rootId = "root"
    val docs = LinkedHashMap<String, Doc>()
    val fileContents = LinkedHashMap<String, ByteArray>()
    val externalContents = LinkedHashMap<Uri, ByteArray>()
    val externalNames = LinkedHashMap<Uri, String>()
    val queryLog = mutableListOf<String>()
    val hiddenDocumentQueries = mutableSetOf<String>()
    val unreadableDocIds = mutableSetOf<String>()
    var failRename: ((Doc, String) -> Boolean)? = null
    var failMove: ((Doc, Doc, Doc) -> Boolean)? = null

    private val docUris = LinkedHashMap<String, Uri>()
    private val childrenUris = LinkedHashMap<String, Uri>()
    private var nextId = 1
    private var nextTimestamp = 1_000_000L

    init {
        every { context.contentResolver } returns contentResolver
        every { Uri.parse(any()) } returns treeUri
        docs[rootId] = Doc(
            id = rootId,
            parentId = null,
            name = "Root",
            mime = Document.MIME_TYPE_DIR,
            size = 0L,
            lastModified = nextTimestamp++,
            flags = DOC_FLAGS
        )
        uriFor(rootId)
    }

    fun installStaticMocks() {
        every { DocumentsContract.getTreeDocumentId(any()) } returns rootId
        every { DocumentsContract.buildDocumentUriUsingTree(any(), any()) } answers {
            uriFor(arg(1))
        }
        every { DocumentsContract.buildChildDocumentsUriUsingTree(any(), any()) } answers {
            childrenUriFor(arg(1))
        }
        every { DocumentsContract.getDocumentId(any()) } answers {
            docIdForUri(arg(0)) ?: error("Unknown document URI")
        }
        every { DocumentsContract.createDocument(any(), any(), any(), any()) } answers {
            val parent = docById(docIdForUri(arg(1))) ?: return@answers null
            if (parent.mime != Document.MIME_TYPE_DIR) return@answers null
            val created = newDoc(
                parentId = parent.id,
                name = arg(3),
                mime = arg(2),
                size = 0L
            )
            uriFor(created.id)
        }
        every { DocumentsContract.renameDocument(any(), any(), any()) } answers {
            val doc = docById(docIdForUri(arg(1))) ?: return@answers null
            val newName = arg<String>(2)
            if (failRename?.invoke(doc, newName) == true) return@answers null
            val rekeyed = rekey(doc, parentId = doc.parentId, name = newName)
            uriFor(rekeyed.id)
        }
        every { DocumentsContract.moveDocument(any(), any(), any(), any()) } answers {
            val doc = docById(docIdForUri(arg(1))) ?: return@answers null
            val sourceParent = docById(docIdForUri(arg(2))) ?: return@answers null
            val destination = docById(docIdForUri(arg(3))) ?: return@answers null
            if (destination.mime != Document.MIME_TYPE_DIR) return@answers null
            if (failMove?.invoke(doc, sourceParent, destination) == true) return@answers null
            val rekeyed = rekey(doc, parentId = destination.id, name = doc.name)
            uriFor(rekeyed.id)
        }
        every { DocumentsContract.deleteDocument(any(), any()) } answers {
            val id = docIdForUri(arg(1)) ?: return@answers false
            if (docs[id] == null) return@answers false
            removeRecursively(id)
            true
        }
    }

    fun installQueryMock() {
        every { contentResolver.query(any(), any(), null, null, null) } answers {
            val uri = arg<Uri>(0)
            val docId = docIdForUri(uri)
            val externalName = externalNames[uri]
            if (docId != null && docs[docId] != null) {
                queryLog.add("doc:$docId")
                val doc = docs[docId]!!
                if (doc.name in hiddenDocumentQueries) emptyCursor() else singleDocCursor(doc)
            } else if (externalName != null) {
                queryLog.add("external:$externalName")
                externalNameCursor(externalName)
            } else {
                val parentId = docIdForChildrenUri(uri) ?: error("Unknown query URI")
                queryLog.add("list:$parentId")
                childrenCursor(docs.values.filter { it.parentId == parentId })
            }
        }
    }

    fun installStreamMocks() {
        every { contentResolver.openInputStream(any<Uri>()) } answers {
            val uri = arg<Uri>(0)
            val external = externalContents[uri]
            if (external != null) {
                java.io.ByteArrayInputStream(external)
            } else {
                val id = docIdForUri(uri)
                if (id == null || id in unreadableDocIds || docs[id] == null) {
                    null
                } else {
                    java.io.ByteArrayInputStream(fileContents[id] ?: ByteArray(0))
                }
            }
        }
        every { contentResolver.openOutputStream(any<Uri>(), any<String>()) } answers {
            val uri = arg<Uri>(0)
            val mode = arg<String>(1)
            val id = docIdForUri(uri)
            if (id == null || docs[id] == null) {
                null
            } else {
                val buffer = java.io.ByteArrayOutputStream()
                if (mode == "wa") buffer.write(fileContents[id] ?: ByteArray(0))
                object : java.io.OutputStream() {
                    private var closed = false
                    override fun write(b: Int) {
                        buffer.write(b)
                    }

                    override fun write(b: ByteArray, off: Int, len: Int) {
                        buffer.write(b, off, len)
                    }

                    override fun close() {
                        if (!closed) {
                            closed = true
                            val bytes = buffer.toByteArray()
                            fileContents[id] = bytes
                            updateDoc(id, size = bytes.size.toLong())
                        }
                    }
                }
            }
        }
        every { contentResolver.getType(any<Uri>()) } returns "application/octet-stream"
    }

    fun stubOpenFileDescriptorFailure() {
        every { contentResolver.openFileDescriptor(any(), any()) } throws
            java.io.IOException("Descripteur indisponible")
    }

    fun addDoc(parentId: String, name: String, isDirectory: Boolean, size: Long = 0L): Doc {
        val mime = if (isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream"
        return newDoc(parentId, name, mime, size)
    }

    fun addFile(parentId: String, name: String, content: String): Doc {
        val bytes = content.toByteArray()
        val doc = addDoc(parentId, name, isDirectory = false, size = bytes.size.toLong())
        fileContents[doc.id] = bytes
        return doc
    }

    fun registerExternalFile(uri: Uri, content: String, displayName: String = "external.bin") {
        externalContents[uri] = content.toByteArray()
        externalNames[uri] = displayName
    }

    fun updateDoc(id: String, size: Long? = null) {
        val doc = docs[id] ?: return
        docs[id] = doc.copy(
            size = size ?: doc.size,
            lastModified = nextTimestamp++
        )
    }

    fun removeDoc(id: String) {
        docs.remove(id)
        docUris.remove(id)
    }

    fun stubOpenFileDescriptor(pfd: ParcelFileDescriptor) {
        every { contentResolver.openFileDescriptor(any(), any()) } returns pfd
    }

    fun resetLog() {
        queryLog.clear()
    }

    private fun newDoc(parentId: String, name: String, mime: String, size: Long): Doc {
        val doc = Doc(
            id = "doc${nextId++}",
            parentId = parentId,
            name = name,
            mime = mime,
            size = size,
            lastModified = nextTimestamp++,
            flags = DOC_FLAGS
        )
        docs[doc.id] = doc
        return doc
    }

    private fun rekey(doc: Doc, parentId: String?, name: String): Doc {
        val oldId = doc.id
        docs.remove(oldId)
        docUris.remove(oldId)
        val movedContent = fileContents.remove(oldId)
        val updated = doc.copy(
            id = "doc${nextId++}",
            parentId = parentId,
            name = name,
            lastModified = nextTimestamp++
        )
        docs[updated.id] = updated
        if (movedContent != null) fileContents[updated.id] = movedContent
        val childIds = docs.values.filter { it.parentId == oldId }.map { it.id }
        for (childId in childIds) {
            docs[childId] = docs[childId]!!.copy(parentId = updated.id)
        }
        return updated
    }

    private fun removeRecursively(id: String) {
        val childIds = docs.values.filter { it.parentId == id }.map { it.id }
        for (childId in childIds) removeRecursively(childId)
        docs.remove(id)
        docUris.remove(id)
        fileContents.remove(id)
    }

    private fun docById(id: String?): Doc? = id?.let { docs[it] }

    private fun docIdForUri(uri: Any?): String? =
        docUris.entries.firstOrNull { it.value === uri }?.key

    private fun docIdForChildrenUri(uri: Any?): String? =
        childrenUris.entries.firstOrNull { it.value === uri }?.key

    private fun uriFor(id: String): Uri =
        docUris.getOrPut(id) { mockk(relaxed = true) }

    private fun childrenUriFor(parentId: String): Uri =
        childrenUris.getOrPut(parentId) { mockk(relaxed = true) }

    private fun emptyCursor(): Cursor = childrenCursor(emptyList())

    private fun externalNameCursor(name: String): Cursor {
        val cursor = mockk<Cursor>(relaxed = true)
        every { cursor.moveToFirst() } returns true
        every { cursor.getColumnIndex(any()) } returns 0
        every { cursor.isNull(any()) } returns false
        every { cursor.getString(any()) } returns name
        every { cursor.close() } returns Unit
        return cursor
    }

    private fun singleDocCursor(doc: Doc): Cursor = buildCursor(listOf(doc), singleDocument = true)

    private fun childrenCursor(rows: List<Doc>): Cursor = buildCursor(rows, singleDocument = false)

    private fun buildCursor(rows: List<Doc>, singleDocument: Boolean): Cursor {
        val cursor = mockk<Cursor>(relaxed = true)
        var index = -1
        fun current(): Doc = rows[index]
        every { cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID) } returns 0
        every { cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME) } returns 1
        every { cursor.getColumnIndex(Document.COLUMN_MIME_TYPE) } returns 2
        every { cursor.getColumnIndex(Document.COLUMN_SIZE) } returns 3
        every { cursor.getColumnIndex(Document.COLUMN_LAST_MODIFIED) } returns 4
        every { cursor.getColumnIndex(Document.COLUMN_FLAGS) } returns 5
        every { cursor.moveToFirst() } answers {
            if (singleDocument && rows.isNotEmpty()) {
                index = 0
                true
            } else {
                false
            }
        }
        every { cursor.moveToNext() } answers {
            index += 1
            index < rows.size
        }
        every { cursor.isNull(any()) } returns false
        every { cursor.getString(any()) } answers {
            val column = arg<Int>(0)
            val doc = current()
            when (column) {
                0 -> doc.id
                1 -> doc.name
                2 -> doc.mime
                else -> null
            }
        }
        every { cursor.getLong(any()) } answers {
            val column = arg<Int>(0)
            val doc = current()
            when (column) {
                3 -> doc.size
                4 -> doc.lastModified
                else -> 0L
            }
        }
        every { cursor.getInt(any()) } answers {
            val column = arg<Int>(0)
            if (column == 5) current().flags else 0
        }
        every { cursor.close() } returns Unit
        return cursor
    }

    private companion object {
        const val DOC_FLAGS = Document.FLAG_SUPPORTS_WRITE or Document.FLAG_DIR_SUPPORTS_CREATE
    }
}
