// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.droidserver.pro.R
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.domain.security.OpenSshPublicKeyParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.droidserver.pro.presentation.components.PixelLogo
import com.droidserver.pro.presentation.screens.DashboardScreen
import com.droidserver.pro.presentation.screens.LogsScreen
import com.droidserver.pro.presentation.screens.SecurityScreen
import com.droidserver.pro.presentation.screens.StorageAndTransfersScreen
import com.droidserver.pro.presentation.splash.NocturneSplashOverlay
import com.droidserver.pro.presentation.theme.AmberWarn
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.CrimsonError
import com.droidserver.pro.presentation.theme.DroidServerTheme
import com.droidserver.pro.presentation.theme.EmeraldActive
import com.droidserver.pro.presentation.theme.SkyAccent
import com.droidserver.pro.presentation.theme.SkySoft
import com.droidserver.pro.presentation.theme.SurfaceDark
import com.droidserver.pro.presentation.theme.SurfaceElevatedDark
import com.droidserver.pro.presentation.theme.TextMuted
import com.droidserver.pro.presentation.theme.TextPrimary
import dagger.hilt.android.AndroidEntryPoint

private data class BottomTab(val label: String, val icon: ImageVector)

private val BottomTabs = listOf(
    BottomTab("Serveur", Icons.Default.Dashboard),
    BottomTab("Stockage", Icons.Default.Folder),
    BottomTab("Sécurité", Icons.Default.Security),
    BottomTab("Journaux", Icons.Default.Terminal)
)

private val PageTitles = listOf("Console du serveur", "Stockage & transferts", "Sécurité & accès", "Journaux & audit")

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Quitte le thème de splash (icône transparente, fond #16171B) avant de créer la fenêtre :
        // l'animation d'ouverture Compose prend le relais sur le même fond.
        setTheme(R.style.Theme_DroidServerPro)
        // Edge-to-edge explicite : barres système transparentes, icônes claires sur fond noir.
        // La TopAppBar et la barre d'onglets gèrent elles-mêmes les inserts (statut / navigation).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        // L'icône système étant transparente, on retire le splash sans animation de sortie.
        runCatching { splashScreen.setOnExitAnimationListener { it.remove() } }
        val playIntro = savedInstanceState == null && animationsEnabled()

        setContent {
            NocturneRoot(playIntro = playIntro) {
                val viewModel: MainViewModel = hiltViewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }

                val folderPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onSharedFolderPicked(uri)
                    }
                }

                val pkcs12PickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        // Sans permission persistante, l'URI du sélecteur système devient
                        // illisible après redémarrage ou mise en arrière-plan prolongée.
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        viewModel.onCustomPkcs12Picked(uri)
                    }
                }

                val importFilesLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        viewModel.importFilesToCurrentFolder(uris)
                    }
                }

                val pubKeyPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        lifecycleScope.launch(Dispatchers.IO) {
                            val content = runCatching {
                                contentResolver.openInputStream(uri)?.use { input ->
                                    OpenSshPublicKeyParser.readBoundedUtf8(input)
                                }.orEmpty()
                            }.getOrDefault("")

                            if (content.isBlank()) {
                                viewModel.showFeedback("Impossible de lire le fichier de clé publique.")
                            } else {
                                viewModel.addSshPublicKey("", content)
                            }
                        }
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ ->
                    viewModel.onStartServerClicked()
                }

                val openFileUri: (Uri, String?) -> Unit = { uri, mimeType ->
                    val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, resolvedMime)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        startActivity(Intent.createChooser(viewIntent, "Ouvrir avec"))
                    } catch (_: ActivityNotFoundException) {
                        viewModel.showFeedback("Aucune application installée ne peut ouvrir ce type de fichier.")
                    } catch (_: Exception) {
                        viewModel.showFeedback("Impossible d'ouvrir ce fichier.")
                    }
                }

                val shareFileUris: (List<Uri>, String?) -> Unit = { uris, mimeType ->
                    if (uris.isNotEmpty()) {
                        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
                        val shareIntent = if (uris.size == 1) {
                            Intent(Intent.ACTION_SEND).apply {
                                type = resolvedMime
                                putExtra(Intent.EXTRA_STREAM, uris.first())
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        } else {
                            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "*/*"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        try {
                            startActivity(Intent.createChooser(shareIntent, "Partager via"))
                        } catch (_: Exception) {
                            viewModel.showFeedback("Impossible de partager ces fichiers.")
                        }
                    }
                }

                LaunchedEffect(state.feedbackMessage) {
                    val msg = state.feedbackMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearFeedback()
                }

                val startWithNotificationCheck: () -> Unit = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.onStartServerClicked()
                    }
                }

                Scaffold(
                    containerColor = CanvasDark,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = SurfaceElevatedDark,
                                contentColor = TextPrimary,
                                actionColor = SkyAccent,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    },
                    topBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CanvasDark)
                                .statusBarsPadding()
                        ) {
                            TopAppBar(
                                windowInsets = WindowInsets(0, 0, 0, 0),
                                title = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        PixelLogo(size = 36.dp)
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = "Nocturne",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = PageTitles.getOrElse(selectedTab) { "" },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    StatusPill(runtime = state.runtime, telemetryFlow = viewModel.liveTelemetry)
                                    Spacer(Modifier.width(12.dp))
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = CanvasDark
                                )
                            )
                        }
                    },
                    bottomBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CanvasDark)
                                .navigationBarsPadding()
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
                                color = SurfaceDark,
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.dp, BorderDark),
                                tonalElevation = 0.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    BottomTabs.forEachIndexed { index, tab ->
                                        val isSelected = selectedTab == index
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(if (isSelected) SkySoft else Color.Transparent)
                                                .clickable { selectedTab = index }
                                                .padding(vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label,
                                                tint = if (isSelected) SkyAccent else TextMuted,
                                                modifier = Modifier.size(21.dp)
                                            )
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isSelected) SkyAccent else TextMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Crossfade(targetState = selectedTab, label = "tabCrossfade") { tab ->
                            when (tab) {
                                0 -> DashboardScreen(
                                    state = state,
                                    telemetryFlow = viewModel.liveTelemetry,
                                    onStart = startWithNotificationCheck,
                                    onStop = viewModel::onStopServerClicked,
                                    onRefreshIp = viewModel::refreshLocalIp,
                                    onToggleSftp = viewModel::setSftpEnabled,
                                    onToggleFtps = viewModel::setFtpsEnabled,
                                    onRequestToggleFtp = viewModel::onFtpToggleRequested,
                                    onConfirmFtpWarning = viewModel::confirmEnableInsecureFtp,
                                    onDismissFtpWarning = viewModel::dismissFtpWarningDialog,
                                    onSetFtpsMode = viewModel::setFtpsMode,
                                    onSetActiveMode = viewModel::setActiveModeEnabled,
                                    onSavePorts = viewModel::updatePorts,
                                    onSetMdnsDiscovery = viewModel::setMdnsDiscoveryEnabled,
                                    onSetKeepAwake = viewModel::setKeepAwakeDuringTransfers,
                                    onSetIdleAutoStopMinutes = viewModel::setIdleAutoStopMinutes,
                                    onNavigateToStorage = { selectedTab = 1 },
                                    onNavigateToSecurity = { selectedTab = 2 }
                                )
                                1 -> StorageAndTransfersScreen(
                                    state = state,
                                    onPickSharedFolder = { folderPickerLauncher.launch(null) },
                                    onSetAccessMode = viewModel::setAccessMode,
                                    onNavigateUp = viewModel::navigateSafUp,
                                    onNavigateInto = viewModel::navigateSafInto,
                                    onRefreshSaf = { viewModel.refreshSafBrowser(forceRefresh = true) },
                                    onCreateFolder = viewModel::createSafFolder,
                                    onImportFiles = { importFilesLauncher.launch(arrayOf("*/*")) },
                                    onOpenFile = openFileUri,
                                    onShareFiles = shareFileUris,
                                    onRenameEntry = viewModel::renameSafEntry,
                                    onDeleteEntry = viewModel::deleteSafEntry,
                                    onDeleteEntries = viewModel::deleteSafEntries,
                                    onOpenTransferFile = { record ->
                                        viewModel.resolveTransferFile(record) { uri, mime ->
                                            openFileUri(uri, mime)
                                        }
                                    },
                                    onShareTransferFile = { record ->
                                        viewModel.resolveTransferFile(record) { uri, mime ->
                                            shareFileUris(listOf(uri), mime)
                                        }
                                    },
                                    onDeleteTransferFile = viewModel::deleteTransferFile,
                                    onClearTransfers = viewModel::clearTransfers
                                )
                                2 -> SecurityScreen(
                                    state = state,
                                    onSaveCredentials = viewModel::updateCredentials,
                                    onGeneratePassword = viewModel::generateStrongPassword,
                                    onAddPublicKey = viewModel::addSshPublicKey,
                                    onPickPublicKeyFile = { pubKeyPickerLauncher.launch(arrayOf("*/*")) },
                                    onRemovePublicKey = viewModel::removeSshPublicKey,
                                    onRegenerateHostKey = viewModel::regenerateHostKey,
                                    onPickCustomPkcs12 = {
                                        pkcs12PickerLauncher.launch(
                                            arrayOf("application/x-pkcs12", "application/octet-stream")
                                        )
                                    },
                                    onResetManagedCert = viewModel::resetToManagedCertificate,
                                    onUpdateSecurityLimits = viewModel::updateSecurityLimits,
                                    onResetBlockedIps = viewModel::resetBlockedIps
                                )
                                3 -> LogsScreen(
                                    state = state,
                                    onClearLogs = viewModel::clearLogs
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun animationsEnabled(): Boolean = runCatching {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)
}

@Composable
private fun NocturneRoot(
    playIntro: Boolean,
    content: @Composable () -> Unit
) {
    DroidServerTheme {
        var showIntro by remember { mutableStateOf(playIntro) }
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            if (showIntro) {
                NocturneSplashOverlay(onFinished = { showIntro = false })
            }
        }
    }
}

@Composable
private fun StatusPill(
    runtime: RuntimeUi,
    telemetryFlow: StateFlow<LiveTelemetryUi>
) {
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    val status = runtime.status
    val statusColor = when (status) {
        ServerLifecycleStatus.RUNNING -> EmeraldActive
        ServerLifecycleStatus.STARTING, ServerLifecycleStatus.STOPPING -> AmberWarn
        ServerLifecycleStatus.ERROR -> CrimsonError
        ServerLifecycleStatus.STOPPED -> TextMuted
    }
    val label = if (status == ServerLifecycleStatus.RUNNING) {
        if (telemetry.activeConnections > 0) "En ligne · ${telemetry.activeConnections}" else "En ligne"
    } else {
        status.label
    }
    Surface(
        color = statusColor.copy(alpha = 0.10f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = statusColor,
                maxLines = 1
            )
        }
    }
}
