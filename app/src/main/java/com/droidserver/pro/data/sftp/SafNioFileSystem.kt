// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.sftp

import com.droidserver.pro.data.storage.SafDocumentMeta
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.ProtocolType
import com.droidserver.pro.domain.model.TransferDirection
import com.droidserver.pro.domain.model.TransferRecord
import com.droidserver.pro.domain.model.EventIdGenerator
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.channels.SeekableByteChannel
import java.nio.file.AccessDeniedException
import java.nio.file.AccessMode as NioAccessMode
import java.nio.file.CopyOption
import java.nio.file.DirectoryStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileStore
import java.nio.file.FileSystem
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.PathMatcher
import java.nio.file.StandardOpenOption
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileAttribute
import java.nio.file.attribute.FileAttributeView
import java.nio.file.attribute.FileTime
import java.nio.file.attribute.GroupPrincipal
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.UserPrincipal
import java.nio.file.attribute.UserPrincipalLookupService
import java.nio.file.spi.FileSystemProvider
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Système de fichiers java.nio.file virtuel adossé au Storage Access Framework (SAF).
 * Optimisé pour des listings instantanés : chaque entrée de répertoire embarque ses
 * métadonnées préchargées en un seul curseur ContentResolver (zéro appel IPC par fichier).
 */
class SafNioFileSystemProvider(
    private val resolver: SafTreeResolver,
    private val rootUriProvider: () -> String?,
    private val accessModeProvider: () -> AccessMode,
    private val usernameProvider: () -> String,
    private val clientIp: String,
    private val onBytesDelta: (bytes: Long, isUpload: Boolean) -> Unit,
    private val onTransferCompleted: (TransferRecord) -> Unit
) : FileSystemProvider() {

    private val fileSystem = SafNioFileSystem(this)

    fun rootFileSystem(): FileSystem = fileSystem

    internal fun normalizeSegments(rawPath: String): List<String> = resolver.normalizeSegments(rawPath)

    override fun getScheme(): String = "saf"

    override fun newFileSystem(uri: URI, env: MutableMap<String, *>?): FileSystem = fileSystem

    override fun getFileSystem(uri: URI): FileSystem = fileSystem

    override fun getPath(uri: URI): Path = SafNioPath(fileSystem, resolver.normalizeSegments(uri.path ?: "/"))

    override fun newByteChannel(
        path: Path,
        options: MutableSet<out OpenOption>,
        vararg attrs: FileAttribute<*>
    ): SeekableByteChannel {
        val safPath = path.toSafPath()
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(safPath.toString())

        val write = options.contains(StandardOpenOption.WRITE) ||
            options.contains(StandardOpenOption.APPEND) ||
            options.contains(StandardOpenOption.CREATE) ||
            options.contains(StandardOpenOption.CREATE_NEW)
        val read = options.contains(StandardOpenOption.READ) || !write
        val truncate = options.contains(StandardOpenOption.TRUNCATE_EXISTING)
        val append = options.contains(StandardOpenOption.APPEND)

        if (write && accessModeProvider() == AccessMode.READ_ONLY) {
            throw AccessDeniedException(safPath.toString(), null, "Dossier partagé en lecture seule")
        }

        val existing = resolver.resolveMeta(rootUri, safPath.virtualPath)
        if (options.contains(StandardOpenOption.CREATE_NEW) && existing != null) {
            throw FileAlreadyExistsException(safPath.toString())
        }

        val targetMeta = when {
            existing != null -> {
                if (existing.isDirectory) throw IOException("Impossible d'ouvrir un dossier comme fichier : $safPath")
                existing
            }
            options.contains(StandardOpenOption.CREATE) ||
                options.contains(StandardOpenOption.CREATE_NEW) ||
                write -> {
                resolver.createOrOpenFileForWrite(rootUri, safPath.virtualPath)
                    ?: throw IOException("Impossible de créer le fichier SAF : $safPath")
            }
            else -> throw NoSuchFileException(safPath.toString())
        }

        val startTime = System.currentTimeMillis()
        val fileName = safPath.fileName?.toString() ?: targetMeta.name

        return resolver.openSeekableChannel(
            rootUriString = rootUri,
            meta = targetMeta,
            readable = read,
            writable = write,
            truncate = truncate,
            append = append,
            onBytesDelta = onBytesDelta,
            onClosed = { totalRead, totalWritten ->
                val duration = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
                if (totalWritten > 0L) {
                    onTransferCompleted(
                        TransferRecord(
                            id = EventIdGenerator.next(),
                            timestampMillis = System.currentTimeMillis(),
                            protocol = ProtocolType.SFTP,
                            direction = TransferDirection.UPLOAD,
                            fileName = fileName,
                            virtualPath = safPath.virtualPath,
                            bytesTransferred = totalWritten,
                            durationMillis = duration,
                            clientIp = clientIp,
                            success = true
                        )
                    )
                } else if (totalRead > 0L) {
                    onTransferCompleted(
                        TransferRecord(
                            id = EventIdGenerator.next(),
                            timestampMillis = System.currentTimeMillis(),
                            protocol = ProtocolType.SFTP,
                            direction = TransferDirection.DOWNLOAD,
                            fileName = fileName,
                            virtualPath = safPath.virtualPath,
                            bytesTransferred = totalRead,
                            durationMillis = duration,
                            clientIp = clientIp,
                            success = true
                        )
                    )
                }
            }
        )
    }

    override fun newDirectoryStream(
        dir: Path,
        filter: DirectoryStream.Filter<in Path>?
    ): DirectoryStream<Path> {
        val safPath = dir.toSafPath()
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(safPath.toString())
        val children = resolver.listChildrenMeta(rootUri, safPath.virtualPath, forceRefresh = false)
            ?: throw NoSuchFileException(safPath.toString())

        val entries = children
            .map { child ->
                SafNioPath(
                    fs = fileSystem,
                    segments = safPath.segments + child.name,
                    preloadedMeta = child
                )
            }
            .filter { candidate -> filter == null || filter.accept(candidate) }

        return object : DirectoryStream<Path> {
            private val used = AtomicBoolean(false)
            override fun iterator(): MutableIterator<Path> {
                check(used.compareAndSet(false, true)) { "DirectoryStream déjà consommé" }
                return entries.toMutableList().iterator()
            }
            override fun close() = Unit
        }
    }

    override fun createDirectory(dir: Path, vararg attrs: FileAttribute<*>) {
        val safPath = dir.toSafPath()
        if (accessModeProvider() == AccessMode.READ_ONLY) {
            throw AccessDeniedException(safPath.toString(), null, "Dossier partagé en lecture seule")
        }
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(safPath.toString())
        val existing = resolver.resolveMeta(rootUri, safPath.virtualPath)
        if (existing != null) throw FileAlreadyExistsException(safPath.toString())
        resolver.createDirectory(rootUri, safPath.virtualPath)
            ?: throw IOException("Impossible de créer le dossier : $safPath")
    }

    override fun delete(path: Path) {
        val safPath = path.toSafPath()
        if (accessModeProvider() == AccessMode.READ_ONLY) {
            throw AccessDeniedException(safPath.toString(), null, "Dossier partagé en lecture seule")
        }
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(safPath.toString())
        if (resolver.resolveMeta(rootUri, safPath.virtualPath) == null) {
            throw NoSuchFileException(safPath.toString())
        }
        if (!resolver.delete(rootUri, safPath.virtualPath)) {
            throw IOException("Suppression impossible (dossier non vide ou refus SAF) : $safPath")
        }
    }

    override fun copy(source: Path, target: Path, vararg options: CopyOption) {
        if (accessModeProvider() == AccessMode.READ_ONLY) {
            throw AccessDeniedException(target.toString())
        }
        val src = source.toSafPath()
        val dst = target.toSafPath()
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(src.toString())
        val srcMeta = resolver.resolveMeta(rootUri, src.virtualPath) ?: throw NoSuchFileException(src.toString())
        if (srcMeta.isDirectory) {
            createDirectory(dst)
            return
        }
        val dstMeta = resolver.createOrOpenFileForWrite(rootUri, dst.virtualPath)
            ?: throw IOException("Impossible de créer la cible SAF : $dst")
        var copied = false
        try {
            resolver.openReadStream(srcMeta).use { input ->
                resolver.openWriteStream(dstMeta).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            copied = true
        } finally {
            if (copied) {
                resolver.refreshMetaAfterWrite(rootUri, dst.virtualPath, dstMeta)
            } else {
                resolver.invalidatePathAndParent(rootUri, dst.virtualPath)
            }
        }
    }

    override fun move(source: Path, target: Path, vararg options: CopyOption) {
        if (accessModeProvider() == AccessMode.READ_ONLY) {
            throw AccessDeniedException(target.toString())
        }
        val src = source.toSafPath()
        val dst = target.toSafPath()
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(src.toString())
        if (resolver.resolveMeta(rootUri, src.virtualPath) == null) {
            throw NoSuchFileException(src.toString())
        }
        if (!resolver.renameOrMove(rootUri, src.virtualPath, dst.virtualPath)) {
            throw IOException("Renommage/déplacement refusé par SAF : $src -> $dst")
        }
    }

    override fun isSameFile(path: Path, path2: Path): Boolean {
        return path.toSafPath().virtualPath == path2.toSafPath().virtualPath
    }

    override fun isHidden(path: Path): Boolean {
        return path.fileName?.toString()?.startsWith(".") == true
    }

    override fun getFileStore(path: Path): FileStore {
        throw UnsupportedOperationException("FileStore non exposé par SAF")
    }

    override fun checkAccess(path: Path, vararg modes: NioAccessMode) {
        val safPath = path.toSafPath()
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(safPath.toString())
        val meta = safPath.preloadedMeta
            ?: resolver.resolveMeta(rootUri, safPath.virtualPath)
            ?: throw NoSuchFileException(safPath.toString())

        if (modes.contains(NioAccessMode.READ) && !meta.canRead) {
            throw AccessDeniedException(safPath.toString())
        }
        if (modes.contains(NioAccessMode.WRITE)) {
            if (accessModeProvider() == AccessMode.READ_ONLY || !meta.canWrite) {
                throw AccessDeniedException(safPath.toString())
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <V : FileAttributeView?> getFileAttributeView(
        path: Path,
        type: Class<V>,
        vararg options: LinkOption
    ): V? {
        val safPath = path.toSafPath()
        if (type == BasicFileAttributeView::class.java || type == PosixFileAttributeView::class.java) {
            return SafPosixAttributeView(safPath) as V
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    override fun <A : BasicFileAttributes?> readAttributes(
        path: Path,
        type: Class<A>,
        vararg options: LinkOption
    ): A {
        val safPath = path.toSafPath()
        val rootUri = rootUriProvider() ?: throw AccessDeniedException(safPath.toString())
        val meta = safPath.preloadedMeta
            ?: resolver.resolveMeta(rootUri, safPath.virtualPath)
            ?: throw NoSuchFileException(safPath.toString())
        return SafPosixAttributes(meta, accessModeProvider(), usernameProvider()) as A
    }

    override fun readAttributes(
        path: Path,
        attributes: String,
        vararg options: LinkOption
    ): MutableMap<String, Any> {
        val attrs = readAttributes(path, PosixFileAttributes::class.java, *options)
        return mutableMapOf(
            "size" to attrs.size(),
            "lastModifiedTime" to attrs.lastModifiedTime(),
            "creationTime" to attrs.creationTime(),
            "lastAccessTime" to attrs.lastAccessTime(),
            "isDirectory" to attrs.isDirectory,
            "isRegularFile" to attrs.isRegularFile,
            "isSymbolicLink" to false,
            "isOther" to false,
            "permissions" to attrs.permissions(),
            "owner" to attrs.owner(),
            "group" to attrs.group()
        )
    }

    override fun setAttribute(
        path: Path,
        attribute: String,
        value: Any,
        vararg options: LinkOption
    ) {
        // Android SAF ne permet pas le changement POSIX chmod/chown arbitraire.
        // Toléré sans crash pour la compatibilité WinSCP/FileZilla lors des transferts.
    }

    private fun Path.toSafPath(): SafNioPath {
        return this as? SafNioPath
            ?: SafNioPath(this@SafNioFileSystemProvider.fileSystem, resolver.normalizeSegments(this.toString()))
    }

    private inner class SafPosixAttributeView(private val safPath: SafNioPath) : PosixFileAttributeView {
        override fun name(): String = "posix"
        override fun readAttributes(): PosixFileAttributes =
            this@SafNioFileSystemProvider.readAttributes(safPath, PosixFileAttributes::class.java)

        override fun setTimes(
            lastModifiedTime: FileTime?,
            lastAccessTime: FileTime?,
            createTime: FileTime?
        ) = Unit

        override fun getOwner(): UserPrincipal = UserPrincipal { usernameProvider() }
        override fun setOwner(owner: UserPrincipal?) = Unit
        override fun setGroup(group: GroupPrincipal?) = Unit
        override fun setPermissions(perms: MutableSet<PosixFilePermission>?) = Unit
    }
}

private class SafPosixAttributes(
    private val meta: SafDocumentMeta,
    private val accessMode: AccessMode,
    private val username: String
) : PosixFileAttributes {
    private val modified = FileTime.from(meta.lastModifiedMillis, TimeUnit.MILLISECONDS)

    override fun lastModifiedTime(): FileTime = modified
    override fun lastAccessTime(): FileTime = modified
    override fun creationTime(): FileTime = modified
    override fun isRegularFile(): Boolean = !meta.isDirectory
    override fun isDirectory(): Boolean = meta.isDirectory
    override fun isSymbolicLink(): Boolean = false
    override fun isOther(): Boolean = false
    override fun size(): Long = if (meta.isDirectory) 0L else meta.sizeBytes
    override fun fileKey(): Any = meta.uri.toString()

    override fun owner(): UserPrincipal = UserPrincipal { username }
    override fun group(): GroupPrincipal = GroupPrincipal { "android" }

    override fun permissions(): MutableSet<PosixFilePermission> {
        val perms = mutableSetOf(PosixFilePermission.OWNER_READ)
        if (accessMode == AccessMode.READ_WRITE && meta.canWrite) {
            perms.add(PosixFilePermission.OWNER_WRITE)
        }
        if (meta.isDirectory) {
            perms.add(PosixFilePermission.OWNER_EXECUTE)
        }
        return perms
    }
}

class SafNioFileSystem(
    private val safProvider: SafNioFileSystemProvider
) : FileSystem() {
    private val open = AtomicBoolean(true)

    override fun provider(): FileSystemProvider = safProvider
    override fun close() { open.set(false) }
    override fun isOpen(): Boolean = open.get()
    override fun isReadOnly(): Boolean = false
    override fun getSeparator(): String = "/"
    override fun getRootDirectories(): MutableIterable<Path> = mutableListOf(SafNioPath(this, emptyList()))
    override fun getFileStores(): MutableIterable<FileStore> = mutableListOf()
    override fun supportedFileAttributeViews(): MutableSet<String> = mutableSetOf("basic", "posix")

    override fun getPath(first: String, vararg more: String): Path {
        val combined = buildString {
            append(first)
            for (part in more) {
                append('/')
                append(part)
            }
        }
        return SafNioPath(this, safProvider.normalizeSegments(combined), isAbsolutePath = true)
    }

    override fun getPathMatcher(syntaxAndPattern: String): PathMatcher {
        return PathMatcher { true }
    }

    override fun getUserPrincipalLookupService(): UserPrincipalLookupService {
        throw UnsupportedOperationException()
    }

    override fun newWatchService(): WatchService {
        throw UnsupportedOperationException()
    }
}

class SafNioPath(
    private val fs: SafNioFileSystem,
    val segments: List<String>,
    val preloadedMeta: SafDocumentMeta? = null,
    private val isAbsolutePath: Boolean = true
) : Path {

    val virtualPath: String = if (segments.isEmpty()) "/" else "/" + segments.joinToString("/")
    private val renderedPath: String = if (isAbsolutePath) virtualPath else segments.joinToString("/")

    override fun getFileSystem(): FileSystem = fs
    override fun isAbsolute(): Boolean = isAbsolutePath
    override fun getRoot(): Path? = if (isAbsolutePath) SafNioPath(fs, emptyList()) else null
    override fun getFileName(): Path? =
        if (segments.isEmpty()) null else SafNioPath(fs, listOf(segments.last()), isAbsolutePath = false)

    override fun getParent(): Path? =
        if (segments.isEmpty()) null else SafNioPath(fs, segments.dropLast(1), isAbsolutePath = isAbsolutePath)

    override fun getNameCount(): Int = segments.size

    override fun getName(index: Int): Path = SafNioPath(fs, listOf(segments[index]), isAbsolutePath = false)

    override fun subpath(beginIndex: Int, endIndex: Int): Path =
        SafNioPath(fs, segments.subList(beginIndex, endIndex), isAbsolutePath = false)

    override fun startsWith(other: Path): Boolean {
        val o = (other as? SafNioPath)?.segments ?: return false
        return o.size <= segments.size && segments.subList(0, o.size) == o
    }

    override fun startsWith(other: String): Boolean = startsWith(fs.getPath(other))

    override fun endsWith(other: Path): Boolean {
        val o = (other as? SafNioPath)?.segments ?: return false
        return o.size <= segments.size && segments.subList(segments.size - o.size, segments.size) == o
    }

    override fun endsWith(other: String): Boolean = endsWith(fs.getPath(other))

    override fun normalize(): Path = this

    override fun resolve(other: Path): Path {
        if (other is SafNioPath) {
            return if (other.isAbsolute) {
                other
            } else {
                SafNioPath(fs, segments + other.segments, isAbsolutePath = isAbsolutePath)
            }
        }
        return resolve(other.toString())
    }

    override fun resolve(other: String): Path {
        return if (other.startsWith("/")) fs.getPath(other) else fs.getPath(virtualPath, other)
    }

    override fun resolveSibling(other: Path): Path = parent?.resolve(other) ?: other
    override fun resolveSibling(other: String): Path = parent?.resolve(other) ?: fs.getPath(other)

    override fun relativize(other: Path): Path {
        val o = (other as? SafNioPath)?.segments ?: return other
        var common = 0
        while (common < segments.size && common < o.size && segments[common] == o[common]) {
            common++
        }
        val ups = List(segments.size - common) { ".." }
        return SafNioPath(fs, ups + o.drop(common), isAbsolutePath = false)
    }

    override fun toUri(): URI = URI("saf", "", virtualPath, null)
    override fun toAbsolutePath(): Path = if (isAbsolutePath) this else SafNioPath(fs, segments, preloadedMeta, true)
    override fun toRealPath(vararg options: LinkOption): Path = toAbsolutePath()
    override fun toFile(): File = throw UnsupportedOperationException("SAF non mappé sur java.io.File")
    override fun register(
        watcher: WatchService,
        events: Array<out java.nio.file.WatchEvent.Kind<*>>,
        vararg modifiers: java.nio.file.WatchEvent.Modifier
    ) = throw UnsupportedOperationException()

    override fun register(
        watcher: WatchService,
        vararg events: java.nio.file.WatchEvent.Kind<*>
    ) = throw UnsupportedOperationException()

    override fun iterator(): MutableIterator<Path> {
        return segments.map { SafNioPath(fs, listOf(it), isAbsolutePath = false) as Path }.toMutableList().iterator()
    }

    override fun compareTo(other: Path): Int = renderedPath.compareTo(other.toString())
    override fun equals(other: Any?): Boolean =
        other is SafNioPath && other.isAbsolutePath == isAbsolutePath && other.segments == segments
    override fun hashCode(): Int = 31 * renderedPath.hashCode() + isAbsolutePath.hashCode()
    override fun toString(): String = renderedPath
}
