// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.repository

import android.net.Uri
import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.model.ServerRuntimeState
import com.droidserver.pro.domain.model.SshAuthorizedKey
import com.droidserver.pro.domain.model.TransferRecord
import kotlinx.coroutines.flow.StateFlow
import java.security.PublicKey

interface ServerConfigRepository {
    val configFlow: StateFlow<ServerConfig>
    suspend fun updateConfig(transform: (ServerConfig) -> ServerConfig)
}

interface CredentialRepository {
    val usernameFlow: StateFlow<String>
    val hasPasswordConfiguredFlow: StateFlow<Boolean>
    val authorizedKeysFlow: StateFlow<List<SshAuthorizedKey>>

    suspend fun setUsername(username: String)
    suspend fun setPassword(rawPassword: CharArray)
    fun generateRandomPassword(length: Int = 16): String
    fun verifyPassword(username: String, password: CharArray): Boolean

    suspend fun addAuthorizedKey(label: String, openSshPublicKey: String): Result<SshAuthorizedKey>
    suspend fun removeAuthorizedKey(keyId: String)
    fun verifyPublicKey(username: String, key: PublicKey): Boolean
}

interface ServerTelemetryRepository {
    val runtimeState: StateFlow<ServerRuntimeState>
    val transferHistory: StateFlow<List<TransferRecord>>
    val serverLogs: StateFlow<List<ServerLogEntry>>

    fun updateRuntimeState(transform: (ServerRuntimeState) -> ServerRuntimeState)
    fun recordTransfer(record: TransferRecord)
    fun appendLog(entry: ServerLogEntry)
    fun clearLogs()
    fun clearTransfers()
    fun addActiveBytes(uploadDelta: Long, downloadDelta: Long)
}

data class SafEntryInfo(
    val name: String,
    val virtualPath: String,
    val uri: Uri,
    val mimeType: String?,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val canWrite: Boolean = true
)

interface StorageRepository {
    fun hasValidSharedFolder(): Boolean
    suspend fun persistTreePermission(uri: Uri): Result<String>
    fun listSharedRootEntries(
        relativePath: String = "/",
        forceRefresh: Boolean = false
    ): Result<List<SafEntryInfo>>
    fun getSharedFolderDisplayName(): String
    fun createFolder(parentPath: String, folderName: String): Result<Unit>
    fun renameEntry(virtualPath: String, newName: String): Result<Unit>
    fun deleteEntry(virtualPath: String): Result<Unit>
    fun deleteEntries(virtualPaths: Collection<String>): Result<Int>
    fun importFilesFromUris(targetDirPath: String, sourceUris: List<Uri>): Result<Int>
    fun resolveEntryUri(virtualPath: String): Pair<Uri, String?>?
}

interface ServerController {
    val runtimeState: StateFlow<ServerRuntimeState>
    fun startServers()
    fun stopServers()
}
