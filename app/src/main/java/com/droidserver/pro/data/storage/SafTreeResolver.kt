// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.storage

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.NonReadableChannelException
import java.nio.channels.NonWritableChannelException
import java.nio.channels.SeekableByteChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Métadonnées complètes d'un nœud SAF récupérées en un seul curseur ContentResolver,
 * évitant les appels IPC multiples de DocumentFile (getName/length/lastModified/isDirectory).
 */
data class SafDocumentMeta(
    val virtualPath: String,
    val documentId: String,
    val uri: Uri,
    val name: String,
    val mimeType: String?,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val canRead: Boolean,
    val canWrite: Boolean
)

/**
 * Résout de façon sécurisée et ultra-rapide les chemins virtuels POSIX ("/dossier/fichier.txt")
 * vers le dossier racine sélectionné via Storage Access Framework (SAF).
 *
 * Optimisations :
 * - Une seule requête ContentResolver par dossier (projection complète sur DocumentsContract).
 * - Cache mémoire à TTL court (5 s) invalidé automatiquement à chaque écriture/suppression/renommage.
 * - Zéro remontée possible hors de la racine SAF.
 */
@Singleton
class SafTreeResolver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private data class CachedMeta(val meta: SafDocumentMeta, val cachedAtMillis: Long)
    private data class CachedDir(val children: List<SafDocumentMeta>, val cachedAtMillis: Long)

    private val metaCache = ConcurrentHashMap<String, CachedMeta>()
    private val dirCache = ConcurrentHashMap<String, CachedDir>()

    fun invalidateAllCaches() {
        metaCache.clear()
        dirCache.clear()
    }

    fun invalidatePathAndParent(
        rootUriString: String?,
        virtualPath: String,
        invalidateDescendants: Boolean = false
    ) {
        if (rootUriString.isNullOrBlank()) return
        val segments = normalizeSegments(virtualPath)
        val norm = toNormalizedString(segments)
        val parent = toNormalizedString(segments.dropLast(1))
        metaCache.remove(cacheKey(rootUriString, norm))
        dirCache.remove(cacheKey(rootUriString, norm))
        dirCache.remove(cacheKey(rootUriString, parent))
        // Un fichier n'a pas de descendants : le balayage complet des caches n'est
        // nécessaire que pour un dossier renommé ou supprimé.
        if (invalidateDescendants) {
            val prefix = if (norm == "/") cacheKey(rootUriString, "/") else cacheKey(rootUriString, norm) + "/"
            metaCache.keys.removeIf { it.startsWith(prefix) }
            dirCache.keys.removeIf { it.startsWith(prefix) }
        }
    }

    fun getRootMeta(treeUriString: String?): SafDocumentMeta? {
        if (treeUriString.isNullOrBlank()) return null
        val key = cacheKey(treeUriString, "/")
        val now = System.currentTimeMillis()
        metaCache[key]?.let { cached ->
            if (now - cached.cachedAtMillis <= CACHE_TTL_MS) return cached.meta
        }

        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return null
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val queried = querySingleDocument(rootDocUri, rootDocId, "/") ?: return null
        if (!queried.isDirectory || !queried.canRead) return null

        metaCache[key] = CachedMeta(queried, now)
        return queried
    }

    fun normalizeSegments(rawPath: String): List<String> {
        val stack = ArrayDeque<String>()
        rawPath.replace('\\', '/')
            .split('/')
            .forEach { segment ->
                when (segment) {
                    "", "." -> Unit
                    ".." -> if (stack.isNotEmpty()) stack.removeLast()
                    else -> stack.addLast(segment)
                }
            }
        return stack.toList()
    }

    fun toNormalizedString(segments: List<String>): String {
        return if (segments.isEmpty()) "/" else "/" + segments.joinToString("/")
    }

    /**
     * Liste tous les enfants d'un dossier en UNE SEULE requête ContentResolver,
     * tout en remplissant le cache de métadonnées pour que les `stat()` SFTP/FTPS
     * suivants s'exécutent en O(1) sans aucun appel IPC supplémentaire.
     */
    fun listChildrenMeta(
        rootUriString: String?,
        virtualPath: String,
        forceRefresh: Boolean = false
    ): List<SafDocumentMeta>? {
        if (rootUriString.isNullOrBlank()) return null
        val segments = normalizeSegments(virtualPath)
        val normPath = toNormalizedString(segments)
        val key = cacheKey(rootUriString, normPath)
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            dirCache[key]?.let { cached ->
                if (now - cached.cachedAtMillis <= CACHE_TTL_MS) {
                    return cached.children
                }
            }
        }

        val dirMeta = resolveMeta(rootUriString, normPath) ?: return null
        if (!dirMeta.isDirectory) return null

        val treeUri = runCatching { Uri.parse(rootUriString) }.getOrNull() ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirMeta.documentId)
        val results = ArrayList<SafDocumentMeta>(64)

        runCatching {
            context.contentResolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                val idxId = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                while (cursor.moveToNext()) {
                    val docId = if (idxId >= 0 && !cursor.isNull(idxId)) cursor.getString(idxId) else null
                    if (docId.isNullOrEmpty()) continue

                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val meta = readMetaFromCursor(
                        cursor = cursor,
                        uri = childUri,
                        docId = docId,
                        virtualPath = normPath,
                        isChildEntry = true
                    ) ?: continue
                    results.add(meta)
                    metaCache[cacheKey(rootUriString, meta.virtualPath)] = CachedMeta(meta, now)
                }
            }
        }.onFailure {
            return null
        }

        pruneCachesIfNeeded(now)
        dirCache[key] = CachedDir(results, now)
        return results
    }

    /**
     * Résout rapidement les métadonnées d'un chemin virtuel en profitant du cache
     * alimenté par les listings de répertoires.
     */
    fun resolveMeta(rootUriString: String?, virtualPath: String): SafDocumentMeta? {
        if (rootUriString.isNullOrBlank()) return null
        val segments = normalizeSegments(virtualPath)
        val normPath = toNormalizedString(segments)
        if (segments.isEmpty()) return getRootMeta(rootUriString)

        val now = System.currentTimeMillis()
        metaCache[cacheKey(rootUriString, normPath)]?.let { cached ->
            if (now - cached.cachedAtMillis <= CACHE_TTL_MS) return cached.meta
        }

        var currentPath = "/"
        var currentMeta = getRootMeta(rootUriString) ?: return null

        for (segment in segments) {
            val nextPath = if (currentPath == "/") "/$segment" else "$currentPath/$segment"
            val cachedNext = metaCache[cacheKey(rootUriString, nextPath)]
            if (cachedNext != null && now - cachedNext.cachedAtMillis <= CACHE_TTL_MS) {
                currentMeta = cachedNext.meta
                currentPath = nextPath
                continue
            }

            val children = listChildrenMeta(rootUriString, currentPath) ?: return null
            val match = children.firstOrNull { it.name == segment } ?: return null
            currentMeta = match
            currentPath = nextPath
        }
        return currentMeta
    }

    fun resolveParentMetaAndName(
        rootUriString: String?,
        virtualPath: String
    ): Pair<SafDocumentMeta, String>? {
        if (rootUriString.isNullOrBlank()) return null
        val segments = normalizeSegments(virtualPath)
        if (segments.isEmpty()) return null
        val parentPath = toNormalizedString(segments.dropLast(1))
        val parentMeta = resolveMeta(rootUriString, parentPath) ?: return null
        if (!parentMeta.isDirectory) return null
        return parentMeta to segments.last()
    }

    fun createDirectory(rootUriString: String?, virtualPath: String): SafDocumentMeta? {
        val (parentMeta, name) = resolveParentMetaAndName(rootUriString, virtualPath) ?: return null
        val normPath = toNormalizedString(normalizeSegments(virtualPath))
        val existing = resolveMeta(rootUriString, normPath)
        if (existing != null) {
            return if (existing.isDirectory) existing else null
        }

        val createdUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentMeta.uri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                name
            )
        }.getOrNull() ?: return null

        invalidatePathAndParent(rootUriString, normPath)
        val docId = runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull() ?: return resolveMeta(rootUriString, normPath)
        val meta = querySingleDocument(createdUri, docId, normPath)
        if (meta != null && !rootUriString.isNullOrBlank()) {
            metaCache[cacheKey(rootUriString, normPath)] = CachedMeta(meta, System.currentTimeMillis())
        }
        return meta
    }

    fun createOrOpenFileForWrite(
        rootUriString: String?,
        virtualPath: String,
        mimeType: String = "application/octet-stream"
    ): SafDocumentMeta? {
        val (parentMeta, name) = resolveParentMetaAndName(rootUriString, virtualPath) ?: return null
        val normPath = toNormalizedString(normalizeSegments(virtualPath))
        val existing = resolveMeta(rootUriString, normPath)
        if (existing != null) {
            return if (!existing.isDirectory) existing else null
        }

        val createdUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentMeta.uri,
                mimeType,
                name
            )
        }.getOrNull() ?: return null

        invalidatePathAndParent(rootUriString, normPath)
        val docId = runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull() ?: return resolveMeta(rootUriString, normPath)
        val meta = querySingleDocument(createdUri, docId, normPath)
        if (meta != null && !rootUriString.isNullOrBlank()) {
            metaCache[cacheKey(rootUriString, normPath)] = CachedMeta(meta, System.currentTimeMillis())
        }
        return meta
    }

    fun delete(rootUriString: String?, virtualPath: String): Boolean {
        val segments = normalizeSegments(virtualPath)
        if (segments.isEmpty()) return false // Interdiction de supprimer la racine SAF
        val normPath = toNormalizedString(segments)
        val meta = resolveMeta(rootUriString, normPath) ?: return false
        val deleted = runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, meta.uri)
        }.getOrDefault(false)
        if (deleted) {
            invalidatePathAndParent(rootUriString, normPath, invalidateDescendants = meta.isDirectory)
        }
        return deleted
    }

    fun renameOrMove(
        rootUriString: String?,
        sourcePath: String,
        targetPath: String
    ): Boolean {
        val srcSegments = normalizeSegments(sourcePath)
        val dstSegments = normalizeSegments(targetPath)
        if (srcSegments.isEmpty() || dstSegments.isEmpty()) return false

        val srcNorm = toNormalizedString(srcSegments)
        val dstNorm = toNormalizedString(dstSegments)
        val srcMeta = resolveMeta(rootUriString, srcNorm) ?: return false
        val srcParentSegments = srcSegments.dropLast(1)
        val dstParentSegments = dstSegments.dropLast(1)
        val newName = dstSegments.last()

        // Renommage dans le même dossier (avec sauvegarde temporaire de la cible pour éviter toute perte)
        if (srcParentSegments == dstParentSegments) {
            if (srcNorm == dstNorm) return true
            val existingDst = resolveMeta(rootUriString, dstNorm)?.takeIf { it.uri != srcMeta.uri }
            val backedUpUri = if (existingDst != null) {
                val backupName = ".droidserver_bak_${System.currentTimeMillis()}_${existingDst.name}"
                runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, existingDst.uri, backupName)
                }.getOrNull()
            } else {
                null
            }

            val renamed = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, srcMeta.uri, newName) != null
            }.getOrDefault(false)

            if (renamed && backedUpUri != null) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, backedUpUri) }
            } else if (!renamed && backedUpUri != null && existingDst != null) {
                runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, backedUpUri, existingDst.name)
                }
            }

            invalidatePathAndParent(rootUriString, srcNorm, invalidateDescendants = srcMeta.isDirectory)
            invalidatePathAndParent(
                rootUriString,
                dstNorm,
                invalidateDescendants = srcMeta.isDirectory || existingDst?.isDirectory == true
            )
            return renamed
        }

        // Déplacement entre dossiers différents
        val srcParentMeta = resolveMeta(rootUriString, toNormalizedString(srcParentSegments)) ?: return false
        val dstParentMeta = resolveMeta(rootUriString, toNormalizedString(dstParentSegments)) ?: return false

        val movedUri = runCatching {
            DocumentsContract.moveDocument(
                context.contentResolver,
                srcMeta.uri,
                srcParentMeta.uri,
                dstParentMeta.uri
            )
        }.getOrNull()

        if (movedUri != null) {
            if (srcSegments.last() != newName) {
                runCatching { DocumentsContract.renameDocument(context.contentResolver, movedUri, newName) }
            }
            invalidatePathAndParent(rootUriString, srcNorm, invalidateDescendants = srcMeta.isDirectory)
            invalidatePathAndParent(rootUriString, dstNorm, invalidateDescendants = srcMeta.isDirectory)
            return true
        }

        // Repli portable : copie flux à flux si le fournisseur SAF ne gère pas moveDocument
        if (srcMeta.isDirectory) return false
        val created = createOrOpenFileForWrite(
            rootUriString,
            dstNorm,
            srcMeta.mimeType ?: "application/octet-stream"
        ) ?: return false
        val copied = runCatching {
            context.contentResolver.openInputStream(srcMeta.uri)?.use { input ->
                context.contentResolver.openOutputStream(created.uri, "wt")?.use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        }.isSuccess
        return if (copied) {
            val ok = runCatching { DocumentsContract.deleteDocument(context.contentResolver, srcMeta.uri) }.getOrDefault(false)
            invalidatePathAndParent(rootUriString, srcNorm, invalidateDescendants = srcMeta.isDirectory)
            invalidatePathAndParent(rootUriString, dstNorm)
            ok
        } else {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, created.uri) }
            invalidatePathAndParent(rootUriString, dstNorm)
            false
        }
    }

    fun openReadStream(meta: SafDocumentMeta) = context.contentResolver.openInputStream(meta.uri)
        ?: throw FileNotFoundException("Impossible d'ouvrir en lecture : ${meta.name}")

    fun openWriteStream(meta: SafDocumentMeta, append: Boolean = false) =
        context.contentResolver.openOutputStream(meta.uri, if (append) "wa" else "wt")
            ?: throw FileNotFoundException("Impossible d'ouvrir en écriture : ${meta.name}")

    fun openSeekableChannel(
        rootUriString: String?,
        meta: SafDocumentMeta,
        readable: Boolean,
        writable: Boolean,
        truncate: Boolean,
        append: Boolean,
        onBytesDelta: (bytes: Long, isUpload: Boolean) -> Unit,
        onClosed: (totalRead: Long, totalWritten: Long) -> Unit
    ): SeekableByteChannel {
        val mode = when {
            writable && readable -> if (truncate) "rwt" else "rw"
            writable -> when {
                append -> "wa"
                truncate -> "wt"
                else -> "w"
            }
            else -> "r"
        }

        val pfd = try {
            context.contentResolver.openFileDescriptor(meta.uri, mode)
        } catch (e: Exception) {
            // Certains fournisseurs SAF n'acceptent pas "rw" ou "rwt" -> repli vers "wt" / "w"
            if (writable) {
                context.contentResolver.openFileDescriptor(meta.uri, if (truncate) "wt" else "w")
            } else {
                throw e
            }
        } ?: throw IOException("Descripteur SAF indisponible pour ${meta.name}")

        return SafSeekableByteChannel(
            pfd = pfd,
            readable = readable,
            writable = writable,
            append = append,
            onBytesDelta = onBytesDelta,
            onClosed = { totalRead, totalWritten ->
                if (writable) {
                    invalidatePathAndParent(rootUriString, meta.virtualPath)
                }
                onClosed(totalRead, totalWritten)
            }
        )
    }

    private fun querySingleDocument(uri: Uri, docId: String, virtualPath: String): SafDocumentMeta? {
        return runCatching {
            context.contentResolver.query(uri, PROJECTION, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                readMetaFromCursor(
                    cursor = cursor,
                    uri = uri,
                    docId = docId,
                    virtualPath = virtualPath,
                    isChildEntry = false
                )
            }
        }.getOrNull()
    }

    private fun readMetaFromCursor(
        cursor: Cursor,
        uri: Uri,
        docId: String,
        virtualPath: String,
        isChildEntry: Boolean
    ): SafDocumentMeta? {
        val idxName = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val idxMime = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val idxSize = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val idxMod = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val idxFlags = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

        val rawName = if (idxName >= 0 && !cursor.isNull(idxName)) cursor.getString(idxName) else null
        val name = if (isChildEntry) {
            if (rawName.isNullOrEmpty()) return null else rawName
        } else {
            rawName ?: "/"
        }
        val mime = if (idxMime >= 0 && !cursor.isNull(idxMime)) cursor.getString(idxMime) else null
        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
        val size = if (!isDir && idxSize >= 0 && !cursor.isNull(idxSize)) {
            cursor.getLong(idxSize).coerceAtLeast(0L)
        } else {
            0L
        }
        val lastMod = if (idxMod >= 0 && !cursor.isNull(idxMod)) cursor.getLong(idxMod) else 0L
        val flags = if (idxFlags >= 0 && !cursor.isNull(idxFlags)) cursor.getInt(idxFlags) else 0
        val canWrite = if (isDir) {
            (flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) != 0 ||
                (flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0
        } else {
            (flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0
        }

        val resolvedVirtualPath = if (isChildEntry) {
            if (virtualPath == "/") "/$name" else "$virtualPath/$name"
        } else {
            virtualPath
        }

        return SafDocumentMeta(
            virtualPath = resolvedVirtualPath,
            documentId = docId,
            uri = uri,
            name = name,
            mimeType = mime,
            isDirectory = isDir,
            sizeBytes = size,
            lastModifiedMillis = lastMod,
            canRead = true,
            canWrite = canWrite
        )
    }

    private fun pruneCachesIfNeeded(now: Long) {
        if (metaCache.size > MAX_META_CACHE_ENTRIES) {
            metaCache.entries.removeIf { now - it.value.cachedAtMillis > CACHE_TTL_MS }
            if (metaCache.size > MAX_META_CACHE_ENTRIES) {
                metaCache.clear()
            }
        }
        if (dirCache.size > MAX_DIR_CACHE_ENTRIES) {
            dirCache.entries.removeIf { now - it.value.cachedAtMillis > CACHE_TTL_MS }
            if (dirCache.size > MAX_DIR_CACHE_ENTRIES) {
                dirCache.clear()
            }
        }
    }

    private fun cacheKey(rootUriString: String, virtualPath: String): String = "$rootUriString|$virtualPath"

    companion object {
        private const val CACHE_TTL_MS = 5_000L
        private const val MAX_META_CACHE_ENTRIES = 4096
        private const val MAX_DIR_CACHE_ENTRIES = 512

        private val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )
    }
}

private class SafSeekableByteChannel(
    private val pfd: ParcelFileDescriptor,
    private val readable: Boolean,
    private val writable: Boolean,
    private val append: Boolean,
    private val onBytesDelta: (bytes: Long, isUpload: Boolean) -> Unit,
    private val onClosed: (totalRead: Long, totalWritten: Long) -> Unit
) : SeekableByteChannel {

    private val inputStream = if (readable) FileInputStream(pfd.fileDescriptor) else null
    private val outputStream = if (writable) FileOutputStream(pfd.fileDescriptor) else null
    private val readChannel: FileChannel? = inputStream?.channel
    private val writeChannel: FileChannel? = outputStream?.channel
    private val primaryChannel: FileChannel = (writeChannel ?: readChannel)
        ?: throw IOException("Canal SAF introuvable")

    private val closed = AtomicBoolean(false)
    private val totalRead = AtomicLong(0L)
    private val totalWritten = AtomicLong(0L)

    init {
        if (append && writable) {
            runCatching { primaryChannel.position(primaryChannel.size()) }
        }
    }

    override fun read(dst: ByteBuffer): Int {
        if (!readable) throw NonReadableChannelException()
        val ch = readChannel ?: throw NonReadableChannelException()
        val n = ch.read(dst)
        if (n > 0) {
            totalRead.addAndGet(n.toLong())
            onBytesDelta(n.toLong(), false)
        }
        return n
    }

    override fun write(src: ByteBuffer): Int {
        if (!writable) throw NonWritableChannelException()
        val ch = writeChannel ?: throw NonWritableChannelException()
        val n = ch.write(src)
        if (n > 0) {
            totalWritten.addAndGet(n.toLong())
            onBytesDelta(n.toLong(), true)
        }
        return n
    }

    override fun position(): Long = primaryChannel.position()

    override fun position(newPosition: Long): SeekableByteChannel {
        primaryChannel.position(newPosition)
        return this
    }

    override fun size(): Long = primaryChannel.size()

    override fun truncate(size: Long): SeekableByteChannel {
        if (!writable) throw NonWritableChannelException()
        (writeChannel ?: throw NonWritableChannelException()).truncate(size)
        return this
    }

    override fun isOpen(): Boolean = !closed.get()

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                if (writable) {
                    runCatching { writeChannel?.force(true) }
                }
                runCatching { writeChannel?.close() }
                runCatching { readChannel?.close() }
                runCatching { inputStream?.close() }
                runCatching { outputStream?.close() }
            } finally {
                runCatching { pfd.close() }
                onClosed(totalRead.get(), totalWritten.get())
            }
        }
    }
}
