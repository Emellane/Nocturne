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
        evictPath(rootUriString, norm, invalidateDescendants)
        dirCache.remove(cacheKey(rootUriString, parent))
    }

    private fun evictPath(rootUriString: String?, normPath: String, includeDescendants: Boolean) {
        if (rootUriString.isNullOrBlank()) return
        metaCache.remove(cacheKey(rootUriString, normPath))
        dirCache.remove(cacheKey(rootUriString, normPath))
        // Un fichier n'a pas de descendants : le balayage complet des caches n'est
        // nécessaire que pour un dossier renommé ou supprimé.
        if (includeDescendants) {
            val prefix = if (normPath == "/") {
                cacheKey(rootUriString, "/")
            } else {
                cacheKey(rootUriString, normPath) + "/"
            }
            metaCache.keys.removeIf { it.startsWith(prefix) }
            dirCache.keys.removeIf { it.startsWith(prefix) }
        }
    }

    private fun putMeta(rootUriString: String?, normPath: String, meta: SafDocumentMeta, now: Long) {
        if (rootUriString.isNullOrBlank()) return
        metaCache[cacheKey(rootUriString, normPath)] = CachedMeta(meta, now)
    }

    private fun cachedAsDirectory(rootUriString: String?, normPath: String): Boolean {
        if (rootUriString.isNullOrBlank()) return false
        val key = cacheKey(rootUriString, normPath)
        return metaCache[key]?.meta?.isDirectory == true || dirCache.containsKey(key)
    }

    private fun upsertDirChild(rootUriString: String?, parentPath: String, child: SafDocumentMeta) {
        if (rootUriString.isNullOrBlank()) return
        val key = cacheKey(rootUriString, parentPath)
        dirCache.computeIfPresent(key) { _, cached ->
            val children = ArrayList<SafDocumentMeta>(cached.children.size + 1)
            for (existing in cached.children) {
                if (existing.documentId == child.documentId || existing.name == child.name) continue
                children.add(existing)
            }
            children.add(child)
            cached.copy(children = children)
        }
    }

    private fun removeDirChild(
        rootUriString: String?,
        parentPath: String,
        documentId: String,
        name: String
    ) {
        if (rootUriString.isNullOrBlank()) return
        val key = cacheKey(rootUriString, parentPath)
        dirCache.computeIfPresent(key) { _, cached ->
            val children = cached.children.filterNot {
                it.documentId == documentId || it.name == name
            }
            if (children.size == cached.children.size) cached else cached.copy(children = children)
        }
    }

    private fun applyRenameToCaches(
        rootUriString: String?,
        srcMeta: SafDocumentMeta,
        srcNorm: String,
        dstNorm: String,
        srcParentPath: String,
        dstParentPath: String,
        newMeta: SafDocumentMeta,
        destinationWasDirectory: Boolean
    ) {
        val now = System.currentTimeMillis()
        evictPath(rootUriString, srcNorm, includeDescendants = srcMeta.isDirectory)
        evictPath(
            rootUriString,
            dstNorm,
            includeDescendants = srcMeta.isDirectory || destinationWasDirectory
        )
        putMeta(rootUriString, dstNorm, newMeta, now)
        removeDirChild(rootUriString, srcParentPath, srcMeta.documentId, srcMeta.name)
        upsertDirChild(rootUriString, dstParentPath, newMeta)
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
        val segments = normalizeSegments(virtualPath)
        val normPath = toNormalizedString(segments)
        val parentPath = toNormalizedString(segments.dropLast(1))
        val (parentMeta, name) = resolveParentMetaAndName(rootUriString, normPath) ?: return null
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

        val docId = runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull()
        val meta = docId?.let { querySingleDocument(createdUri, it, normPath) }
            ?.takeIf { it.name == name }
        if (meta != null) {
            val now = System.currentTimeMillis()
            putMeta(rootUriString, normPath, meta, now)
            upsertDirChild(rootUriString, parentPath, meta)
            return meta
        }
        invalidatePathAndParent(rootUriString, normPath)
        return resolveMeta(rootUriString, normPath)
    }

    fun createOrOpenFileForWrite(
        rootUriString: String?,
        virtualPath: String,
        mimeType: String = "application/octet-stream"
    ): SafDocumentMeta? {
        val segments = normalizeSegments(virtualPath)
        val normPath = toNormalizedString(segments)
        val parentPath = toNormalizedString(segments.dropLast(1))
        val (parentMeta, name) = resolveParentMetaAndName(rootUriString, normPath) ?: return null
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

        val docId = runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull()
        val meta = docId?.let { querySingleDocument(createdUri, it, normPath) }
            ?.takeIf { !it.isDirectory && it.name == name }
        if (meta != null) {
            val now = System.currentTimeMillis()
            putMeta(rootUriString, normPath, meta, now)
            upsertDirChild(rootUriString, parentPath, meta)
            return meta
        }
        invalidatePathAndParent(rootUriString, normPath)
        return resolveMeta(rootUriString, normPath)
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
            val parentPath = toNormalizedString(segments.dropLast(1))
            evictPath(rootUriString, normPath, includeDescendants = meta.isDirectory)
            removeDirChild(rootUriString, parentPath, meta.documentId, meta.name)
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
        val srcParentPath = toNormalizedString(srcParentSegments)
        val dstParentPath = toNormalizedString(dstParentSegments)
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

            val renamedUri = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, srcMeta.uri, newName)
            }.getOrNull()

            if (renamedUri == null) {
                if (backedUpUri != null && existingDst != null) {
                    val restoredUri = runCatching {
                        DocumentsContract.renameDocument(
                            context.contentResolver,
                            backedUpUri,
                            existingDst.name
                        )
                    }.getOrNull()
                    val restoredId = restoredUri?.let {
                        runCatching { DocumentsContract.getDocumentId(it) }.getOrNull()
                    }
                    val restoredMeta = if (restoredUri != null && restoredId != null) {
                        querySingleDocument(restoredUri, restoredId, dstNorm)
                            ?.takeIf { it.name == existingDst.name }
                    } else {
                        null
                    }
                    if (restoredMeta != null) {
                        val now = System.currentTimeMillis()
                        evictPath(rootUriString, dstNorm, includeDescendants = existingDst.isDirectory)
                        putMeta(rootUriString, dstNorm, restoredMeta, now)
                        upsertDirChild(rootUriString, dstParentPath, restoredMeta)
                    } else {
                        // La cible est restée sous son nom de sauvegarde ou n'a pas pu être relue.
                        invalidatePathAndParent(rootUriString, dstNorm, existingDst.isDirectory)
                    }
                }
                return false
            }

            var backupRemoved = false
            if (backedUpUri != null) {
                backupRemoved = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, backedUpUri)
                }.getOrDefault(false)
            }

            val renamedId = runCatching { DocumentsContract.getDocumentId(renamedUri) }.getOrNull()
            val newMeta = renamedId?.let { querySingleDocument(renamedUri, it, dstNorm) }
                ?.takeIf { it.name == newName }
            if (newMeta == null) {
                invalidatePathAndParent(rootUriString, srcNorm, srcMeta.isDirectory)
                invalidatePathAndParent(
                    rootUriString,
                    dstNorm,
                    srcMeta.isDirectory || existingDst?.isDirectory == true
                )
                return true
            }
            val dstWasDir = cachedAsDirectory(rootUriString, dstNorm) ||
                existingDst?.isDirectory == true
            applyRenameToCaches(
                rootUriString = rootUriString,
                srcMeta = srcMeta,
                srcNorm = srcNorm,
                dstNorm = dstNorm,
                srcParentPath = srcParentPath,
                dstParentPath = dstParentPath,
                newMeta = newMeta,
                destinationWasDirectory = dstWasDir
            )
            if (!backupRemoved && backedUpUri != null && !rootUriString.isNullOrBlank()) {
                // La sauvegarde n'a pas pu être supprimée : forcer un listing frais du dossier.
                dirCache.remove(cacheKey(rootUriString, srcParentPath))
            }
            return true
        }

        // Déplacement entre dossiers différents
        val srcParentMeta = resolveMeta(rootUriString, srcParentPath) ?: return false
        val dstParentMeta = resolveMeta(rootUriString, dstParentPath) ?: return false

        val movedUri = runCatching {
            DocumentsContract.moveDocument(
                context.contentResolver,
                srcMeta.uri,
                srcParentMeta.uri,
                dstParentMeta.uri
            )
        }.getOrNull()

        if (movedUri != null) {
            val finalUri = if (srcMeta.name != newName) {
                runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, movedUri, newName)
                }.getOrNull()
            } else {
                movedUri
            }
            val finalId = finalUri?.let {
                runCatching { DocumentsContract.getDocumentId(it) }.getOrNull()
            }
            val queriedMeta = if (finalUri != null && finalId != null) {
                querySingleDocument(finalUri, finalId, dstNorm)
            } else {
                null
            }
            val newMeta = queriedMeta?.takeIf { it.name == newName }
            if (newMeta != null) {
                val dstWasDir = cachedAsDirectory(rootUriString, dstNorm)
                applyRenameToCaches(
                    rootUriString = rootUriString,
                    srcMeta = srcMeta,
                    srcNorm = srcNorm,
                    dstNorm = dstNorm,
                    srcParentPath = srcParentPath,
                    dstParentPath = dstParentPath,
                    newMeta = newMeta,
                    destinationWasDirectory = dstWasDir
                )
            } else {
                // Le déplacement a réussi mais le nom final n'est pas certifié :
                // invalider les deux côtés plutôt que de corrompre le cache.
                invalidatePathAndParent(rootUriString, srcNorm, srcMeta.isDirectory)
                invalidatePathAndParent(rootUriString, dstNorm, srcMeta.isDirectory)
                val actualName = queriedMeta?.name ?: if (finalUri == null) srcMeta.name else null
                if (actualName != null && actualName != newName) {
                    val actualPath = if (dstParentPath == "/") {
                        "/$actualName"
                    } else {
                        "$dstParentPath/$actualName"
                    }
                    invalidatePathAndParent(rootUriString, actualPath, srcMeta.isDirectory)
                }
            }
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
            val input = context.contentResolver.openInputStream(srcMeta.uri)
                ?: throw IOException("Flux source illisible : ${srcMeta.name}")
            input.use { source ->
                val output = context.contentResolver.openOutputStream(created.uri, "wt")
                    ?: throw IOException("Flux cible indisponible : $dstNorm")
                output.use { target ->
                    source.copyTo(target, bufferSize = 64 * 1024)
                }
            }
        }.isSuccess
        if (!copied) {
            val cleaned = runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, created.uri)
            }.getOrDefault(false)
            if (cleaned) {
                evictPath(rootUriString, dstNorm, includeDescendants = false)
                removeDirChild(rootUriString, dstParentPath, created.documentId, created.name)
            } else {
                invalidatePathAndParent(rootUriString, dstNorm, invalidateDescendants = false)
            }
            return false
        }

        refreshMetaAfterWrite(rootUriString, dstNorm, created)
        val ok = runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, srcMeta.uri)
        }.getOrDefault(false)
        if (ok) {
            evictPath(rootUriString, srcNorm, includeDescendants = false)
            removeDirChild(rootUriString, srcParentPath, srcMeta.documentId, srcMeta.name)
        }
        return ok
    }

    fun openReadStream(meta: SafDocumentMeta) = context.contentResolver.openInputStream(meta.uri)
        ?: throw FileNotFoundException("Impossible d'ouvrir en lecture : ${meta.name}")

    fun openWriteStream(meta: SafDocumentMeta, append: Boolean = false) =
        context.contentResolver.openOutputStream(meta.uri, if (append) "wa" else "wt")
            ?: throw FileNotFoundException("Impossible d'ouvrir en écriture : ${meta.name}")

    /**
     * Relit les métadonnées d'un fichier qui vient d'être écrit (une seule requête
     * ciblée) puis met à jour le cache du fichier et le listing du dossier parent
     * sans invalider ce dernier. En cas d'échec, les entrées concernées sont invalidées.
     */
    fun refreshMetaAfterWrite(
        rootUriString: String?,
        virtualPath: String,
        knownMeta: SafDocumentMeta? = null
    ): SafDocumentMeta? {
        if (rootUriString.isNullOrBlank()) return null
        val segments = normalizeSegments(virtualPath)
        if (segments.isEmpty()) return null
        val normPath = toNormalizedString(segments)
        val expectedName = segments.last()
        val base = knownMeta ?: resolveMeta(rootUriString, normPath)
        if (base == null || base.isDirectory || base.name != expectedName) {
            invalidatePathAndParent(rootUriString, normPath)
            return null
        }
        val refreshed = querySingleDocument(base.uri, base.documentId, normPath)
            ?.takeIf { !it.isDirectory && it.name == expectedName }
        if (refreshed == null) {
            invalidatePathAndParent(rootUriString, normPath)
            return null
        }
        val now = System.currentTimeMillis()
        putMeta(rootUriString, normPath, refreshed, now)
        upsertDirChild(rootUriString, toNormalizedString(segments.dropLast(1)), refreshed)
        return refreshed
    }

    private fun patchMetaAfterWrite(
        rootUriString: String?,
        meta: SafDocumentMeta,
        finalSizeBytes: Long
    ) {
        if (rootUriString.isNullOrBlank()) return
        val segments = normalizeSegments(meta.virtualPath)
        if (segments.isEmpty()) return
        val normPath = toNormalizedString(segments)
        val now = System.currentTimeMillis()
        val updated = meta.copy(
            virtualPath = normPath,
            sizeBytes = finalSizeBytes.coerceAtLeast(0L),
            lastModifiedMillis = now
        )
        putMeta(rootUriString, normPath, updated, now)
        upsertDirChild(rootUriString, toNormalizedString(segments.dropLast(1)), updated)
    }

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
            onClosed = { totalRead, totalWritten, finalSize ->
                if (writable) {
                    if (finalSize != null) {
                        patchMetaAfterWrite(rootUriString, meta, finalSize)
                    } else {
                        refreshMetaAfterWrite(rootUriString, meta.virtualPath, meta)
                    }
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
    private val onClosed: (totalRead: Long, totalWritten: Long, finalSize: Long?) -> Unit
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
            val finalSize = if (writable) runCatching { primaryChannel.size() }.getOrNull() else null
            try {
                runCatching { writeChannel?.close() }
                runCatching { readChannel?.close() }
            } finally {
                runCatching { pfd.close() }
                onClosed(totalRead.get(), totalWritten.get(), finalSize)
            }
        }
    }
}
