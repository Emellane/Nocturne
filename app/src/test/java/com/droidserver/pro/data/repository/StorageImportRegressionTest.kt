// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.repository

import android.net.Uri
import android.provider.DocumentsContract
import com.droidserver.pro.data.storage.FakeSafProvider
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.repository.ServerConfigRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests JVM de l'import de fichiers vers SAF : chaque fichier est importé dans
 * sa propre transaction (fichier temporaire puis renommage), afin qu'un échec
 * ne détruise jamais un fichier existant ni n'interrompe le reste du lot.
 */
class StorageImportRegressionTest {

    private lateinit var provider: FakeSafProvider
    private lateinit var resolver: SafTreeResolver
    private lateinit var repository: StorageRepositoryImpl

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentsContract::class)
        provider = FakeSafProvider()
        provider.installStaticMocks()
        resolver = SafTreeResolver(provider.context)
        provider.installQueryMock()
        provider.installStreamMocks()
        val configRepo = mockk<ServerConfigRepository> {
            every { configFlow } returns MutableStateFlow(ServerConfig(sharedFolderUri = ROOT))
        }
        repository = StorageRepositoryImpl(provider.context, configRepo, resolver)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `import imports all files and atomically replaces an existing target`() {
        val inbox = provider.addDoc(provider.rootId, "inbox", isDirectory = true)
        provider.addFile(inbox.id, "a.txt", "old-a")
        val uriA = mockk<Uri>()
        provider.registerExternalFile(uriA, "new-a", "a.txt")
        val uriB = mockk<Uri>()
        provider.registerExternalFile(uriB, "content-b", "b.txt")

        val imported = repository.importFilesFromUris("/inbox", listOf(uriA, uriB)).getOrThrow()

        assertEquals(2, imported)
        assertEquals("new-a", content("/inbox/a.txt"))
        assertEquals("content-b", content("/inbox/b.txt"))
        assertNoTempFiles()
    }

    @Test
    fun `partial batch failure keeps existing destination and imports remaining files`() {
        val inbox = provider.addDoc(provider.rootId, "inbox", isDirectory = true)
        provider.addFile(inbox.id, "bad.bin", "precious")
        val good = mockk<Uri>()
        provider.registerExternalFile(good, "good-content", "good.bin")
        val bad = mockk<Uri>(relaxed = true)
        every { bad.lastPathSegment } returns "bad.bin"
        // Aucun flux source pour `bad` : l'ouverture du flux renvoie null.

        val imported = repository.importFilesFromUris("/inbox", listOf(bad, good)).getOrThrow()

        assertEquals(1, imported)
        assertEquals("good-content", content("/inbox/good.bin"))
        assertEquals("precious", content("/inbox/bad.bin"))
        assertNoTempFiles()
    }

    @Test
    fun `import fails when no file could be imported and preserves existing targets`() {
        val inbox = provider.addDoc(provider.rootId, "inbox", isDirectory = true)
        provider.addFile(inbox.id, "bad.bin", "precious")
        val bad = mockk<Uri>(relaxed = true)
        every { bad.lastPathSegment } returns "bad.bin"

        val result = repository.importFilesFromUris("/inbox", listOf(bad))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.isNotBlank() == true)
        assertEquals("precious", content("/inbox/bad.bin"))
        assertNoTempFiles()
    }

    private fun assertNoTempFiles() {
        assertTrue(provider.docs.values.none { it.name.startsWith(".nocturne_import_") })
    }

    private fun content(path: String): String? {
        val meta = resolver.resolveMeta(ROOT, path) ?: return null
        return provider.fileContents[meta.documentId]?.let { String(it) }
    }

    private companion object {
        const val ROOT = "content://com.example.documents/tree/root"
    }
}
