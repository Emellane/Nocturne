// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.droidserver.pro.data.network.LocalNetworkMonitor
import com.droidserver.pro.data.security.AndroidKeystoreCryptoManager
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.FtpsMode
import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.domain.model.SshAuthorizedKey
import com.droidserver.pro.domain.model.TransferRecord
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.SafEntryInfo
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.repository.StorageRepository
import com.droidserver.pro.domain.security.BruteForceGuard
import com.droidserver.pro.domain.usecase.StartValidationResult
import com.droidserver.pro.domain.usecase.ToggleServerUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Partie stable de l'état runtime : ne change qu'aux transitions de cycle de vie,
 * changements d'IP ou erreurs. Les débits/connexions temps réel (mis à jour chaque
 * seconde) sont exposés séparément par [LiveTelemetryUi].
 */
data class RuntimeUi(
    val status: ServerLifecycleStatus = ServerLifecycleStatus.STOPPED,
    val localIpAddress: String = "127.0.0.1",
    val sftpActive: Boolean = false,
    val ftpsActive: Boolean = false,
    val ftpActive: Boolean = false,
    val lastError: String? = null
)

/** Télémétrie volatile (1 Hz max) consommée uniquement par les petits composables dédiés. */
data class LiveTelemetryUi(
    val activeConnections: Int = 0,
    val uploadBytesPerSecond: Long = 0L,
    val downloadBytesPerSecond: Long = 0L,
    val totalBytesTransferred: Long = 0L
)

data class MainUiState(
    val config: ServerConfig = ServerConfig(),
    val runtime: RuntimeUi = RuntimeUi(),
    val username: String = "android",
    val hasPasswordConfigured: Boolean = false,
    val authorizedKeys: List<SshAuthorizedKey> = emptyList(),
    val hostKeyFingerprint: String = "",
    val transfers: List<TransferRecord> = emptyList(),
    val logs: List<ServerLogEntry> = emptyList(),
    val safCurrentPath: String = "/",
    val safEntries: List<SafEntryInfo> = emptyList(),
    val feedbackMessage: String? = null,
    val showFtpSecurityWarningDialog: Boolean = false,
    val credentialsSavedTick: Int = 0
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val configRepository: ServerConfigRepository,
    private val credentialRepository: CredentialRepository,
    private val telemetryRepository: ServerTelemetryRepository,
    private val storageRepository: StorageRepository,
    private val toggleServerUseCase: ToggleServerUseCase,
    private val cryptoManager: AndroidKeystoreCryptoManager,
    private val networkMonitor: LocalNetworkMonitor,
    private val bruteForceGuard: BruteForceGuard
) : ViewModel() {

    private val safPathFlow = MutableStateFlow("/")
    private val safEntriesFlow = MutableStateFlow<List<SafEntryInfo>>(emptyList())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val ftpWarningDialogFlow = MutableStateFlow(false)
    private val fingerprintFlow = MutableStateFlow("")
    private val credentialsSavedTickFlow = MutableStateFlow(0)

    private val stableRuntimeFlow = telemetryRepository.runtimeState
        .map { runtime ->
            RuntimeUi(
                status = runtime.status,
                localIpAddress = runtime.localIpAddress,
                sftpActive = runtime.sftpStatus.active,
                ftpsActive = runtime.ftpsStatus.active,
                ftpActive = runtime.ftpStatus.active,
                lastError = runtime.lastError
            )
        }
        .distinctUntilChanged()

    /**
     * Flux séparé pour les compteurs temps réel : ses émissions (débits chaque seconde)
     * n'invalident plus le [MainUiState] ni les écrans qui n'affichent pas ces valeurs.
     */
    val liveTelemetry: StateFlow<LiveTelemetryUi> = telemetryRepository.runtimeState
        .map { runtime ->
            LiveTelemetryUi(
                activeConnections = runtime.activeConnections,
                uploadBytesPerSecond = runtime.uploadBytesPerSecond,
                downloadBytesPerSecond = runtime.downloadBytesPerSecond,
                totalBytesTransferred = runtime.totalBytesTransferred
            )
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = LiveTelemetryUi()
        )

    val uiState: StateFlow<MainUiState> = combine(
        configRepository.configFlow,
        stableRuntimeFlow,
        credentialRepository.usernameFlow,
        credentialRepository.hasPasswordConfiguredFlow,
        credentialRepository.authorizedKeysFlow,
        telemetryRepository.transferHistory,
        telemetryRepository.serverLogs,
        safPathFlow,
        safEntriesFlow,
        feedbackFlow,
        ftpWarningDialogFlow,
        fingerprintFlow,
        credentialsSavedTickFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        MainUiState(
            config = values[0] as ServerConfig,
            runtime = values[1] as RuntimeUi,
            username = values[2] as String,
            hasPasswordConfigured = values[3] as Boolean,
            authorizedKeys = values[4] as List<SshAuthorizedKey>,
            transfers = values[5] as List<TransferRecord>,
            logs = values[6] as List<ServerLogEntry>,
            safCurrentPath = values[7] as String,
            safEntries = values[8] as List<SafEntryInfo>,
            feedbackMessage = values[9] as String?,
            showFtpSecurityWarningDialog = values[10] as Boolean,
            hostKeyFingerprint = values[11] as String,
            credentialsSavedTick = values[12] as Int
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Une erreur de génération/lecture de clé ne doit pas empêcher l'IP et
            // l'explorateur SAF de s'initialiser.
            fingerprintFlow.value = runCatching {
                cryptoManager.getHostKeyFingerprintSha256()
            }.getOrDefault("")
            refreshLocalIp()
            refreshSafBrowser("/")
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    fun refreshLocalIp() {
        viewModelScope.launch(Dispatchers.IO) {
            val ip = networkMonitor.getLocalIpv4Address()
            telemetryRepository.updateRuntimeState { it.copy(localIpAddress = ip) }
        }
    }

    fun onStartServerClicked() {
        when (val result = toggleServerUseCase.start()) {
            is StartValidationResult.Ready -> Unit
            is StartValidationResult.Blocked -> {
                feedbackFlow.value = result.reason
            }
        }
    }

    fun onStopServerClicked() {
        toggleServerUseCase.stop()
    }

    fun setSftpEnabled(enabled: Boolean) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(sftpEnabled = enabled) }
        }
    }

    fun setFtpsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(ftpsEnabled = enabled) }
        }
    }

    fun onFtpToggleRequested(enabled: Boolean) {
        if (enabled) {
            ftpWarningDialogFlow.value = true
        } else {
            viewModelScope.launch {
                configRepository.updateConfig { it.copy(ftpEnabled = false) }
            }
        }
    }

    fun confirmEnableInsecureFtp() {
        ftpWarningDialogFlow.value = false
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(ftpEnabled = true) }
        }
    }

    fun dismissFtpWarningDialog() {
        ftpWarningDialogFlow.value = false
    }

    fun updatePorts(sftpPort: Int, ftpsPort: Int, ftpPort: Int, passiveStart: Int, passiveEnd: Int) {
        viewModelScope.launch {
            configRepository.updateConfig {
                it.copy(
                    sftpPort = sftpPort.coerceIn(1024, 65535),
                    ftpsPort = ftpsPort.coerceIn(1024, 65535),
                    ftpPort = ftpPort.coerceIn(1024, 65535),
                    passivePortStart = passiveStart.coerceIn(1024, 65534),
                    passivePortEnd = passiveEnd.coerceIn(passiveStart.coerceIn(1024, 65534), 65535)
                )
            }
            feedbackFlow.value = "Ports enregistrés."
        }
    }

    fun setFtpsMode(mode: FtpsMode) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(ftpsMode = mode) }
        }
    }

    fun setActiveModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(activeModeEnabled = enabled) }
        }
    }

    fun setAccessMode(mode: AccessMode) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(accessMode = mode) }
        }
    }

    fun setMdnsDiscoveryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(mdnsDiscoveryEnabled = enabled) }
        }
    }

    fun setKeepAwakeDuringTransfers(enabled: Boolean) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(keepAwakeDuringTransfers = enabled) }
        }
    }

    fun setIdleAutoStopMinutes(minutes: Int) {
        viewModelScope.launch {
            configRepository.updateConfig { it.copy(idleAutoStopMinutes = minutes.coerceAtLeast(0)) }
        }
    }

    fun onSharedFolderPicked(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            storageRepository.persistTreePermission(uri)
                .onSuccess { folderName ->
                    feedbackFlow.value = "Dossier partagé configuré : $folderName"
                    refreshSafBrowser("/")
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Erreur lors de la sélection du dossier SAF"
                }
        }
    }

    fun onCustomPkcs12Picked(uri: Uri) {
        viewModelScope.launch {
            configRepository.updateConfig {
                it.copy(
                    customPkcs12Uri = uri.toString(),
                    customPkcs12Label = uri.lastPathSegment ?: "Certificat PKCS#12 personnalisé"
                )
            }
            feedbackFlow.value = "Certificat FTPS personnalisé importé."
        }
    }

    fun resetToManagedCertificate() {
        viewModelScope.launch {
            configRepository.updateConfig {
                it.copy(
                    customPkcs12Uri = null,
                    customPkcs12Label = "Certificat auto-signé géré (TLS 1.2 / 1.3)"
                )
            }
            feedbackFlow.value = "Certificat TLS géré réactivé."
        }
    }

    fun refreshSafBrowser(path: String = safPathFlow.value, forceRefresh: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = storageRepository.listSharedRootEntries(path, forceRefresh)
            res.onSuccess { entries ->
                safPathFlow.value = path
                safEntriesFlow.value = entries
            }.onFailure {
                safEntriesFlow.value = emptyList()
            }
        }
    }

    fun navigateSafUp() {
        val current = safPathFlow.value
        if (current == "/") return
        val parent = current.substringBeforeLast('/').ifBlank { "/" }
        refreshSafBrowser(parent)
    }

    fun navigateSafInto(folderName: String) {
        val current = safPathFlow.value
        val next = if (current == "/") "/$folderName" else "$current/$folderName"
        refreshSafBrowser(next)
    }

    fun showFeedback(message: String) {
        feedbackFlow.value = message
    }

    fun createSafFolder(folderName: String) {
        val parent = safPathFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            storageRepository.createFolder(parent, folderName)
                .onSuccess {
                    feedbackFlow.value = "Dossier « ${folderName.trim()} » créé."
                    refreshSafBrowser(parent)
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Impossible de créer le dossier."
                }
        }
    }

    fun renameSafEntry(virtualPath: String, newName: String) {
        val current = safPathFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            storageRepository.renameEntry(virtualPath, newName)
                .onSuccess {
                    feedbackFlow.value = "Renommé en « ${newName.trim()} »."
                    refreshSafBrowser(current)
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Impossible de renommer cet élément."
                }
        }
    }

    fun deleteSafEntry(virtualPath: String) {
        val current = safPathFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            storageRepository.deleteEntry(virtualPath)
                .onSuccess {
                    feedbackFlow.value = "Élément supprimé."
                    refreshSafBrowser(current)
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Suppression impossible."
                }
        }
    }

    fun deleteSafEntries(virtualPaths: Collection<String>) {
        if (virtualPaths.isEmpty()) return
        val current = safPathFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            storageRepository.deleteEntries(virtualPaths)
                .onSuccess { count ->
                    feedbackFlow.value = if (count > 1) {
                        "$count éléments supprimés."
                    } else {
                        "1 élément supprimé."
                    }
                    refreshSafBrowser(current)
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Suppression impossible."
                }
        }
    }

    fun importFilesToCurrentFolder(sourceUris: List<Uri>) {
        if (sourceUris.isEmpty()) return
        val current = safPathFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            storageRepository.importFilesFromUris(current, sourceUris)
                .onSuccess { count ->
                    feedbackFlow.value = if (count > 1) {
                        "$count fichiers importés dans $current."
                    } else {
                        "1 fichier importé dans $current."
                    }
                    refreshSafBrowser(current)
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Erreur lors de l'importation."
                }
        }
    }

    fun resolveTransferFile(
        record: TransferRecord,
        onResolved: (Uri, String?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val candidatePath = record.virtualPath.ifBlank { "/${record.fileName}" }
            val resolved = storageRepository.resolveEntryUri(candidatePath)
            if (resolved != null) {
                withContext(Dispatchers.Main) {
                    onResolved(resolved.first, resolved.second)
                }
            } else {
                feedbackFlow.value = "Fichier introuvable dans le dossier partagé (déplacé ou supprimé)."
            }
        }
    }

    fun deleteTransferFile(record: TransferRecord) {
        val candidatePath = record.virtualPath.ifBlank { "/${record.fileName}" }
        deleteSafEntry(candidatePath)
    }

    fun updateCredentials(username: String, newPassword: String) {
        val trimmedUsername = username.trim()
        if (trimmedUsername.isBlank()) {
            feedbackFlow.value = "Le nom d'utilisateur ne peut pas être vide."
            return
        }
        val passwordProvided = newPassword.isNotBlank()
        // Valider AVANT toute écriture pour ne jamais modifier partiellement les identifiants.
        if (passwordProvided && newPassword.length < 8) {
            feedbackFlow.value = "Le mot de passe doit contenir au moins 8 caractères."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val saved = runCatching {
                credentialRepository.setUsername(trimmedUsername)
                if (passwordProvided) {
                    val chars = newPassword.toCharArray()
                    try {
                        credentialRepository.setPassword(chars)
                    } finally {
                        chars.fill('\u0000')
                    }
                }
            }
            saved
                .onSuccess {
                    credentialsSavedTickFlow.value += 1
                    feedbackFlow.value = "Identifiants enregistrés de manière chiffrée."
                }
                .onFailure { err ->
                    feedbackFlow.value = err.message ?: "Impossible d'enregistrer les identifiants."
                }
        }
    }

    fun generateStrongPassword(): String {
        return credentialRepository.generateRandomPassword(16)
    }

    fun addSshPublicKey(label: String, keyLine: String) {
        viewModelScope.launch(Dispatchers.IO) {
            credentialRepository.addAuthorizedKey(label, keyLine)
                .onSuccess {
                    feedbackFlow.value = "Clé publique SSH ajoutée (${it.algorithm})."
                }
                .onFailure { e ->
                    feedbackFlow.value = "Clé SSH invalide : ${e.message}"
                }
        }
    }

    fun removeSshPublicKey(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            credentialRepository.removeAuthorizedKey(id)
        }
    }

    fun regenerateHostKey() {
        viewModelScope.launch(Dispatchers.IO) {
            val fp = withContext(Dispatchers.IO) { cryptoManager.regenerateHostKeyPair() }
            fingerprintFlow.value = fp
            feedbackFlow.value = "Nouvelle clé d'hôte SSH générée (RSA 3072 bits)."
        }
    }

    fun updateSecurityLimits(
        maxConnections: Int,
        maxFailedAttempts: Int,
        lockoutSeconds: Int,
        allowPasswordAuth: Boolean,
        allowPublicKeyAuth: Boolean
    ) {
        viewModelScope.launch {
            configRepository.updateConfig {
                it.copy(
                    maxConcurrentConnections = maxConnections.coerceIn(1, 32),
                    maxFailedAttempts = maxFailedAttempts.coerceIn(2, 20),
                    lockoutDurationSeconds = lockoutSeconds.coerceIn(30, 3600),
                    allowPasswordAuth = allowPasswordAuth,
                    allowPublicKeyAuth = allowPublicKeyAuth
                )
            }
            feedbackFlow.value = "Paramètres de sécurité mis à jour."
        }
    }

    fun resetBlockedIps() {
        bruteForceGuard.resetAll()
        feedbackFlow.value = "Liste des adresses IP bloquées réinitialisée."
    }

    fun clearLogs() = telemetryRepository.clearLogs()
    fun clearTransfers() = telemetryRepository.clearTransfers()
}
