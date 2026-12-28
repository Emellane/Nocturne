// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.ftp

import com.droidserver.pro.data.storage.SafDocumentMeta
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.TransferDirection
import com.droidserver.pro.domain.model.TransferRecord
import com.droidserver.pro.domain.model.EventIdGenerator
import org.apache.ftpserver.ftplet.FileSystemFactory
import org.apache.ftpserver.ftplet.FileSystemView
import org.apache.ftpserver.ftplet.FtpException
import org.apache.ftpserver.ftplet.FtpFile
import org.apache.ftpserver.ftplet.User
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pont Apache FtpServer <-> Android Storage Access Framework (SAF).
 * Optimisé par préchargement en un seul curseur ContentResolver pour des commandes
 * LIST / MLSD rapides même sur des dossiers volumineux.
 */
class SafFtpFileSystemFactory(
    private val resolver: SafTreeResolver,
    private val rootUriProvider: () -> String?,
    private val accessModeProvider: () -> AccessMode,
    private val protocol: ProtocolType,
    private val onBytesDelta: (bytes: Long, isUpload: Boolean) -> Unit,
    private val onTransferCompleted: (TransferRecord) -> Unit
) : FileSystemFactory {

    override fun createFileSystemView(user: User): FileSystemView {
        if (rootUriProvider().isNullOrBlank()) {
            throw FtpException("Aucun dossier partagé SAF configuré.")
        }
        return SafFtpFileSystemView(
            user = user,
            resolver = resolver,
            rootUriProvider = rootUriProvider,
            accessModeProvider = accessModeProvider,
            protocol = protocol,
            onBytesDelta = onBytesDelta,
            onTransferCompleted = onTransferCompleted
        )
    }
}

class SafFtpFileSystemView(
    private val user: User,
    private val resolver: SafTreeResolver,
    private val rootUriProvider: () -> String?,
    private val accessModeProvider: () -> AccessMode,
    private val protocol: ProtocolType,
    private val onBytesDelta: (bytes: Long, isUpload: Boolean) -> Unit,
    private val onTransferCompleted: (TransferRecord) -> Unit
) : FileSystemView {

    private var currentDir: String = "/"

    override fun getHomeDirectory(): FtpFile = createFtpFile("/")

    override fun getWorkingDirectory(): FtpFile = createFtpFile(currentDir)

    override fun changeWorkingDirectory(dir: String): Boolean {
        val target = resolveVirtualPath(dir)
        val meta = resolver.resolveMeta(rootUriProvider(), target)
        return if (meta != null && meta.isDirectory) {
            currentDir = target
            true
        } else {
            false
        }
    }

    override fun getFile(file: String): FtpFile {
        val target = resolveVirtualPath(file)
        return createFtpFile(target)
    }

    override fun isRandomAccessible(): Boolean = false

    override fun dispose() = Unit

    private fun resolveVirtualPath(raw: String): String {
        val combined = if (raw.startsWith("/")) raw else {
            if (currentDir == "/") "/$raw" else "$currentDir/$raw"
        }
        return resolver.toNormalizedString(resolver.normalizeSegments(combined))
    }

    private fun createFtpFile(virtualPath: String, preloadedMeta: SafDocumentMeta? = null): FtpFile {
        return SafFtpFile(
            virtualPath = virtualPath,
            username = user.name,
            resolver = resolver,
            rootUriProvider = rootUriProvider,
            accessModeProvider = accessModeProvider,
            protocol = protocol,
            onBytesDelta = onBytesDelta,
            onTransferCompleted = onTransferCompleted,
            preloadedMeta = preloadedMeta
        )
    }
}

class SafFtpFile(
    private val virtualPath: String,
    private val username: String,
    private val resolver: SafTreeResolver,
    private val rootUriProvider: () -> String?,
    private val accessModeProvider: () -> AccessMode,
    private val protocol: ProtocolType,
    private val onBytesDelta: (bytes: Long, isUpload: Boolean) -> Unit,
    private val onTransferCompleted: (TransferRecord) -> Unit,
    private val preloadedMeta: SafDocumentMeta? = null
) : FtpFile {

    @Volatile
    private var cachedMeta: SafDocumentMeta? = preloadedMeta

    @Volatile
    private var metaResolved: Boolean = preloadedMeta != null

    private fun meta(): SafDocumentMeta? {
        if (metaResolved) return cachedMeta
        val resolved = resolver.resolveMeta(rootUriProvider(), virtualPath)
        cachedMeta = resolved
        metaResolved = true
        return resolved
    }

    private fun invalidateMeta() {
        cachedMeta = null
        metaResolved = false
    }

    override fun getAbsolutePath(): String = virtualPath

    override fun getName(): String {
        if (virtualPath == "/") return "/"
        return virtualPath.substringAfterLast('/')
    }

    override fun isHidden(): Boolean = name.startsWith(".")

    override fun isDirectory(): Boolean = meta()?.isDirectory == true

    override fun isFile(): Boolean {
        val m = meta() ?: return false
        return !m.isDirectory
    }

    override fun doesExist(): Boolean = meta() != null

    override fun isReadable(): Boolean = meta()?.canRead == true

    override fun isWritable(): Boolean {
        if (accessModeProvider() == AccessMode.READ_ONLY) return false
        val existing = meta()
        if (existing != null) return existing.canWrite
        // Vérifie les droits d'écriture sur le parent si le fichier n'existe pas encore
        val parentPair = resolver.resolveParentMetaAndName(rootUriProvider(), virtualPath)
        return parentPair?.first?.canWrite == true
    }

    override fun isRemovable(): Boolean {
        return virtualPath != "/" && isWritable
    }

    override fun getOwnerName(): String = username

    override fun getGroupName(): String = "android"

    override fun getLinkCount(): Int = if (isDirectory) 2 else 1

    override fun getLastModified(): Long = meta()?.lastModifiedMillis ?: 0L

    override fun setLastModified(time: Long): Boolean = false

    override fun getSize(): Long {
        val m = meta() ?: return 0L
        return if (m.isDirectory) 0L else m.sizeBytes
    }

    override fun getPhysicalFile(): Any = virtualPath

    override fun mkdir(): Boolean {
        if (accessModeProvider() == AccessMode.READ_ONLY) return false
        val created = resolver.createDirectory(rootUriProvider(), virtualPath) != null
        if (created) invalidateMeta()
        return created
    }

    override fun delete(): Boolean {
        if (!isRemovable) return false
        val deleted = resolver.delete(rootUriProvider(), virtualPath)
        if (deleted) invalidateMeta()
        return deleted
    }

    override fun move(destination: FtpFile): Boolean {
        if (accessModeProvider() == AccessMode.READ_ONLY) return false
        val moved = resolver.renameOrMove(rootUriProvider(), virtualPath, destination.absolutePath)
        if (moved) invalidateMeta()
        return moved
    }

    override fun listFiles(): List<FtpFile> {
        val rootUri = rootUriProvider() ?: return emptyList()
        val children = resolver.listChildrenMeta(rootUri, virtualPath, forceRefresh = false) ?: return emptyList()
        return children.map { child ->
            SafFtpFile(
                virtualPath = child.virtualPath,
                username = username,
                resolver = resolver,
                rootUriProvider = rootUriProvider,
                accessModeProvider = accessModeProvider,
                protocol = protocol,
                onBytesDelta = onBytesDelta,
                onTransferCompleted = onTransferCompleted,
                preloadedMeta = child
            )
        }
    }

    override fun createOutputStream(offset: Long): OutputStream {
        if (accessModeProvider() == AccessMode.READ_ONLY) {
            throw IOException("Dossier partagé en lecture seule")
        }
        if (offset < 0L) throw IOException("Offset de reprise invalide : $offset")
        val rootUri = rootUriProvider() ?: throw IOException("Racine SAF invalide")
        val target = resolver.createOrOpenFileForWrite(rootUri, virtualPath)
            ?: throw IOException("Impossible de créer le fichier : $virtualPath")
        cachedMeta = target
        metaResolved = true
        if (offset > 0L) {
            return createResumeOutputStream(rootUri, target, offset)
        }
        val rawOut = resolver.openWriteStream(target, append = false)
        val start = System.currentTimeMillis()
        val fileName = name

        return object : FilterOutputStream(rawOut) {
            private var totalWritten = 0L
            private var ioFailed = false
            private val closed = AtomicBoolean(false)

            override fun write(b: Int) {
                try {
                    out.write(b)
                    totalWritten += 1
                    onBytesDelta(1L, true)
                } catch (e: IOException) {
                    ioFailed = true
                    throw e
                }
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                try {
                    out.write(b, off, len)
                    if (len > 0) {
                        totalWritten += len
                        onBytesDelta(len.toLong(), true)
                    }
                } catch (e: IOException) {
                    ioFailed = true
                    throw e
                }
            }

            override fun close() {
                if (closed.compareAndSet(false, true)) {
                    try {
                        super.close()
                    } catch (e: IOException) {
                        ioFailed = true
                        throw e
                    } finally {
                        val refreshed = resolver.refreshMetaAfterWrite(rootUri, virtualPath, target)
                        if (refreshed != null) {
                            cachedMeta = refreshed
                            metaResolved = true
                        } else {
                            invalidateMeta()
                        }
                        onTransferCompleted(
                            TransferRecord(
                                id = EventIdGenerator.next(),
                                timestampMillis = System.currentTimeMillis(),
                                protocol = protocol,
                                direction = TransferDirection.UPLOAD,
                                fileName = fileName,
                                virtualPath = virtualPath,
                                bytesTransferred = totalWritten,
                                durationMillis = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                                clientIp = "Client $protocol",
                                success = !ioFailed
                            )
                        )
                    }
                }
            }
        }
    }

    private fun createResumeOutputStream(
        rootUri: String,
        target: SafDocumentMeta,
        offset: Long
    ): OutputStream {
        val start = System.currentTimeMillis()
        val fileName = name
        var ioFailed = false
        val closed = AtomicBoolean(false)
        // "rw" sans troncature : on positionne le curseur à l'offset demandé par REST.
        val channel = resolver.openSeekableChannel(
            rootUriString = rootUri,
            meta = target,
            readable = true,
            writable = true,
            truncate = false,
            append = false,
            onBytesDelta = { bytes, isUpload -> onBytesDelta(bytes, isUpload) },
            onClosed = { _, totalWritten ->
                val refreshed = resolver.resolveMeta(rootUri, virtualPath)
                if (refreshed != null) {
                    cachedMeta = refreshed
                    metaResolved = true
                } else {
                    invalidateMeta()
                }
                onTransferCompleted(
                    TransferRecord(
                        id = EventIdGenerator.next(),
                        timestampMillis = System.currentTimeMillis(),
                        protocol = protocol,
                        direction = TransferDirection.UPLOAD,
                        fileName = fileName,
                        virtualPath = virtualPath,
                        bytesTransferred = totalWritten,
                        durationMillis = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                        clientIp = "Client $protocol",
                        success = !ioFailed
                    )
                )
            }
        )
        try {
            channel.position(offset)
        } catch (t: Throwable) {
            runCatching { channel.close() }
            throw IOException("Reprise à l'offset $offset impossible pour $virtualPath", t)
        }

        return object : OutputStream() {
            override fun write(b: Int) {
                write(byteArrayOf(b.toByte()), 0, 1)
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (len <= 0) return
                try {
                    val buffer = ByteBuffer.wrap(b, off, len)
                    while (buffer.hasRemaining()) {
                        channel.write(buffer)
                    }
                } catch (e: IOException) {
                    ioFailed = true
                    throw e
                }
            }

            override fun close() {
                if (closed.compareAndSet(false, true)) {
                    try {
                        channel.close()
                    } catch (e: IOException) {
                        ioFailed = true
                        throw e
                    }
                }
            }
        }
    }

    override fun createInputStream(offset: Long): InputStream {
        val m = meta() ?: throw IOException("Fichier introuvable : $virtualPath")
        val rawIn = resolver.openReadStream(m)
        if (offset > 0L) {
            var remaining = offset
            while (remaining > 0L) {
                val skipped = rawIn.skip(remaining)
                if (skipped <= 0L) {
                    if (rawIn.read() == -1) break
                    remaining--
                } else {
                    remaining -= skipped
                }
            }
        }
        val start = System.currentTimeMillis()
        val fileName = name

        return object : FilterInputStream(rawIn) {
            private var totalRead = 0L
            private var ioFailed = false
            private val closed = AtomicBoolean(false)

            override fun read(): Int {
                return try {
                    val v = `in`.read()
                    if (v != -1) {
                        totalRead += 1
                        onBytesDelta(1L, false)
                    }
                    v
                } catch (e: IOException) {
                    ioFailed = true
                    throw e
                }
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                return try {
                    val n = `in`.read(b, off, len)
                    if (n > 0) {
                        totalRead += n
                        onBytesDelta(n.toLong(), false)
                    }
                    n
                } catch (e: IOException) {
                    ioFailed = true
                    throw e
                }
            }

            override fun close() {
                if (closed.compareAndSet(false, true)) {
                    try {
                        super.close()
                    } catch (e: IOException) {
                        ioFailed = true
                        throw e
                    } finally {
                        onTransferCompleted(
                            TransferRecord(
                                id = EventIdGenerator.next(),
                                timestampMillis = System.currentTimeMillis(),
                                protocol = protocol,
                                direction = TransferDirection.DOWNLOAD,
                                fileName = fileName,
                                virtualPath = virtualPath,
                                bytesTransferred = totalRead,
                                durationMillis = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                                clientIp = "Client $protocol",
                                success = !ioFailed
                            )
                        )
                    }
                }
            }
        }
    }
}
