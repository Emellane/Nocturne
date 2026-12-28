// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.droidserver.pro.data.storage.SafTreeResolver
import com.droidserver.pro.domain.repository.SafEntryInfo
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.StorageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ServerConfigRepository,
    private val safResolver: SafTreeResolver
) : StorageRepository {

    override fun hasValidSharedFolder(): Boolean {
        val uri = configRepository.configFlow.value.sharedFolderUri
        return safResolver.getRootMeta(uri) != null
    }

    override suspend fun persistTreePermission(uri: Uri): Result<String> {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            safResolver.invalidateAllCaches()
            val rootMeta = safResolver.getRootMeta(uri.toString())
                ?: error("Impossible de lire le dossier sélectionné via SAF.")
            val displayName = rootMeta.name.ifBlank { uri.lastPathSegment ?: "Dossier SAF" }
            configRepository.updateConfig {
                it.copy(sharedFolderUri = uri.toString(), sharedFolderName = displayName)
            }
            displayName
        }
    }

    override fun listSharedRootEntries(
        relativePath: String,
        forceRefresh: Boolean
    ): Result<List<SafEntryInfo>> {
        return runCatching {
            val uri = configRepository.configFlow.value.sharedFolderUri
                ?: error("Aucun dossier partagé sélectionné.")
            val children = safResolver.listChildrenMeta(uri, relativePath, forceRefresh)
                ?: error("Dossier introuvable : $relativePath")

            children
                .map { child ->
                    SafEntryInfo(
                        name = child.name,
                        virtualPath = child.virtualPath,
                        uri = child.uri,
                        mimeType = child.mimeType,
                        isDirectory = child.isDirectory,
                        sizeBytes = if (child.isDirectory) 0L else child.sizeBytes,
                        lastModifiedMillis = child.lastModifiedMillis,
                        canWrite = child.canWrite
                    )
                }
                .sortedWith(compareByDescending<SafEntryInfo> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    override fun getSharedFolderDisplayName(): String {
        return configRepository.configFlow.value.sharedFolderName
    }

    override fun createFolder(parentPath: String, folderName: String): Result<Unit> {
        return runCatching {
            val cleanName = sanitizeFileName(folderName)
                ?: error("Nom de dossier invalide.")
            val rootUri = configRepository.configFlow.value.sharedFolderUri
                ?: error("Aucun dossier partagé sélectionné.")
            val targetPath = joinVirtualPath(parentPath, cleanName)
            safResolver.createDirectory(rootUri, targetPath)
                ?: error("Impossible de créer le dossier « $cleanName ».")
        }
    }

    override fun renameEntry(virtualPath: String, newName: String): Result<Unit> {
        return runCatching {
            val cleanName = sanitizeFileName(newName)
                ?: error("Nouveau nom invalide.")
            val rootUri = configRepository.configFlow.value.sharedFolderUri
                ?: error("Aucun dossier partagé sélectionné.")
            val segments = safResolver.normalizeSegments(virtualPath)
            if (segments.isEmpty()) error("Impossible de renommer la racine.")
            val parentPath = safResolver.toNormalizedString(segments.dropLast(1))
            val targetPath = joinVirtualPath(parentPath, cleanName)
            if (!safResolver.renameOrMove(rootUri, virtualPath, targetPath)) {
                error("Impossible de renommer en « $cleanName ».")
            }
        }
    }

    override fun deleteEntry(virtualPath: String): Result<Unit> {
        return runCatching {
            val rootUri = configRepository.configFlow.value.sharedFolderUri
                ?: error("Aucun dossier partagé sélectionné.")
            if (!safResolver.delete(rootUri, virtualPath)) {
                error("Suppression refusée par le système de fichiers Android.")
            }
        }
    }

    override fun deleteEntries(virtualPaths: Collection<String>): Result<Int> {
        return runCatching {
            val rootUri = configRepository.configFlow.value.sharedFolderUri
                ?: error("Aucun dossier partagé sélectionné.")
            var deletedCount = 0
            virtualPaths.forEach { path ->
                if (safResolver.delete(rootUri, path)) {
                    deletedCount++
                }
            }
            if (deletedCount == 0 && virtualPaths.isNotEmpty()) {
                error("Aucun élément n'a pu être supprimé.")
            }
            deletedCount
        }
    }

    override fun importFilesFromUris(targetDirPath: String, sourceUris: List<Uri>): Result<Int> {
        return runCatching {
            val rootUri = configRepository.configFlow.value.sharedFolderUri
                ?: error("Aucun dossier partagé sélectionné.")
            var imported = 0
            var lastFailureMessage: String? = null
            for (srcUri in sourceUris) {
                // Chaque fichier est importé dans sa propre transaction : un échec
                // n'interrompt pas le lot et ne détruit jamais un fichier existant.
                val outcome = runCatching {
                    val displayName = resolveDisplayName(srcUri) ?: "fichier_${System.currentTimeMillis()}"
                    val cleanName = sanitizeFileName(displayName) ?: "fichier_${System.currentTimeMillis()}"
                    val mimeType = runCatching { context.contentResolver.getType(srcUri) }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "application/octet-stream"
                    val tempName = ".nocturne_import_${System.currentTimeMillis()}_${System.nanoTime()}"
                    val tempPath = joinVirtualPath(targetDirPath, tempName)
                    val tempMeta = safResolver.createOrOpenFileForWrite(rootUri, tempPath, mimeType)
                        ?: error("Impossible de créer le fichier temporaire pour « $cleanName ».")
                    val copied = runCatching {
                        val input = context.contentResolver.openInputStream(srcUri)
                            ?: throw java.io.IOException("Flux source illisible : $cleanName")
                        input.use { source ->
                            safResolver.openWriteStream(tempMeta, append = false).use { output ->
                                source.copyTo(output, bufferSize = 64 * 1024)
                            }
                        }
                    }
                    if (copied.isFailure) {
                        runCatching { safResolver.delete(rootUri, tempPath) }
                        throw copied.exceptionOrNull() ?: java.io.IOException("Copie impossible : $cleanName")
                    }
                    runCatching { safResolver.refreshMetaAfterWrite(rootUri, tempPath, tempMeta) }
                    val targetPath = joinVirtualPath(targetDirPath, cleanName)
                    if (!safResolver.renameOrMove(rootUri, tempPath, targetPath)) {
                        runCatching { safResolver.delete(rootUri, tempPath) }
                        error("Impossible de finaliser l'import de « $cleanName ».")
                    }
                    imported++
                }
                if (outcome.isFailure) {
                    lastFailureMessage = outcome.exceptionOrNull()?.message
                }
            }
            if (imported == 0 && sourceUris.isNotEmpty()) {
                error(
                    lastFailureMessage?.takeIf { it.isNotBlank() }
                        ?: "Aucun fichier n'a pu être importé."
                )
            }
            imported
        }
    }

    override fun resolveEntryUri(virtualPath: String): Pair<Uri, String?>? {
        val rootUri = configRepository.configFlow.value.sharedFolderUri ?: return null
        val meta = safResolver.resolveMeta(rootUri, virtualPath) ?: return null
        return meta.uri to meta.mimeType
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun joinVirtualPath(parentPath: String, childName: String): String {
        val normParent = safResolver.toNormalizedString(safResolver.normalizeSegments(parentPath))
        return if (normParent == "/") "/$childName" else "$normParent/$childName"
    }

    private fun sanitizeFileName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") return null
        if (trimmed.contains('/') || trimmed.contains('\\')) return null
        return trimmed
    }
}
