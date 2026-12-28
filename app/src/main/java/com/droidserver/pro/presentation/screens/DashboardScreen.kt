// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droidserver.pro.domain.model.FtpsMode
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.presentation.LiveTelemetryUi
import com.droidserver.pro.presentation.MainUiState
import com.droidserver.pro.presentation.components.ProCard
import com.droidserver.pro.presentation.components.ProDivider
import com.droidserver.pro.presentation.components.ProSectionHeader
import com.droidserver.pro.presentation.components.ProSegmentedBar
import com.droidserver.pro.presentation.components.ProToggleTile
import com.droidserver.pro.presentation.components.QrCodeCanvas
import com.droidserver.pro.presentation.components.proSwitchColors
import com.droidserver.pro.presentation.components.proTextFieldColors
import com.droidserver.pro.presentation.theme.AmberWarn
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.BorderSubtleDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.CrimsonError
import com.droidserver.pro.presentation.theme.CrimsonSoft
import com.droidserver.pro.presentation.theme.EmeraldActive
import com.droidserver.pro.presentation.theme.SkyAccent
import com.droidserver.pro.presentation.theme.SkySoft
import com.droidserver.pro.presentation.theme.SurfaceDark
import com.droidserver.pro.presentation.theme.SurfaceElevatedDark
import com.droidserver.pro.presentation.theme.SurfaceRecessedDark
import com.droidserver.pro.presentation.theme.TextMuted
import com.droidserver.pro.presentation.theme.TextPrimary
import com.droidserver.pro.presentation.theme.TextSecondary
import com.droidserver.pro.presentation.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun DashboardScreen(
    state: MainUiState,
    telemetryFlow: StateFlow<LiveTelemetryUi>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRefreshIp: () -> Unit,
    onToggleSftp: (Boolean) -> Unit,
    onToggleFtps: (Boolean) -> Unit,
    onRequestToggleFtp: (Boolean) -> Unit,
    onConfirmFtpWarning: () -> Unit,
    onDismissFtpWarning: () -> Unit,
    onSetFtpsMode: (FtpsMode) -> Unit,
    onSetActiveMode: (Boolean) -> Unit,
    onSavePorts: (Int, Int, Int, Int, Int) -> Unit,
    onSetMdnsDiscovery: (Boolean) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit,
    onSetIdleAutoStopMinutes: (Int) -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToSecurity: () -> Unit
) {
    val isRunning = state.runtime.status == ServerLifecycleStatus.RUNNING ||
        state.runtime.status == ServerLifecycleStatus.STARTING ||
        state.runtime.status == ServerLifecycleStatus.STOPPING
    val clipboard = LocalClipboardManager.current

    var sftpPortText by remember(state.config.sftpPort) { mutableStateOf(state.config.sftpPort.toString()) }
    var ftpsPortText by remember(state.config.ftpsPort) { mutableStateOf(state.config.ftpsPort.toString()) }
    var ftpPortText by remember(state.config.ftpPort) { mutableStateOf(state.config.ftpPort.toString()) }
    var passiveStartText by remember(state.config.passivePortStart) { mutableStateOf(state.config.passivePortStart.toString()) }
    var passiveEndText by remember(state.config.passivePortEnd) { mutableStateOf(state.config.passivePortEnd.toString()) }

    var portsExpanded by remember { mutableStateOf(false) }
    var copiedSftpCmd by remember { mutableStateOf(false) }
    var copiedIp by remember { mutableStateOf(false) }
    var qrDialogTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(copiedSftpCmd) {
        if (copiedSftpCmd) {
            delay(1500L)
            copiedSftpCmd = false
        }
    }
    LaunchedEffect(copiedIp) {
        if (copiedIp) {
            delay(1500L)
            copiedIp = false
        }
    }

    if (state.showFtpSecurityWarningDialog) {
        AlertDialog(
            onDismissRequest = onDismissFtpWarning,
            containerColor = SurfaceElevatedDark,
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = AmberWarn) },
            title = { Text("Activer FTP non chiffré ?", color = TextPrimary) },
            text = {
                Text(
                    "Le protocole FTP standard transmet vos identifiants et vos fichiers en clair sur le Wi-Fi. " +
                        "Privilégiez SFTP ou FTPS. Activez FTP uniquement sur un réseau privé de confiance.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmFtpWarning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarn,
                        contentColor = CanvasDark
                    )
                ) {
                    Text("Activer FTP", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissFtpWarning) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    qrDialogTarget?.let { (label, uriValue) ->
        AlertDialog(
            onDismissRequest = { qrDialogTarget = null },
            containerColor = SurfaceElevatedDark,
            title = { Text("QR Code · $label", color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QrCodeCanvas(content = uriValue, size = 216.dp)
                    Text(
                        text = uriValue,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = SkyAccent
                    )
                    Text(
                        text = "Scannez depuis un autre appareil ou un client compatible sur le même Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(uriValue))
                        qrDialogTarget = null
                    }
                ) {
                    Text("Copier l'URI", color = SkyAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { qrDialogTarget = null }) {
                    Text("Fermer", color = TextSecondary)
                }
            }
        )
    }

    val missingFolder = state.config.sharedFolderUri.isNullOrBlank()
    val missingCredentials = !state.hasPasswordConfigured && state.authorizedKeys.isEmpty()
    val missingSteps = listOf(missingFolder, missingCredentials).count { it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Console principale du serveur
        val statusColor = when (state.runtime.status) {
            ServerLifecycleStatus.RUNNING -> EmeraldActive
            ServerLifecycleStatus.ERROR -> CrimsonError
            ServerLifecycleStatus.STARTING, ServerLifecycleStatus.STOPPING -> AmberWarn
            ServerLifecycleStatus.STOPPED -> TextPrimary
        }
        val statusTitle = when (state.runtime.status) {
            ServerLifecycleStatus.RUNNING -> "En écoute"
            ServerLifecycleStatus.STARTING -> "Démarrage…"
            ServerLifecycleStatus.STOPPING -> "Arrêt…"
            ServerLifecycleStatus.ERROR -> "Erreur"
            ServerLifecycleStatus.STOPPED -> "Arrêté"
        }
        val statusSubtitle = when (state.runtime.status) {
            ServerLifecycleStatus.RUNNING -> "Visible sur ${state.runtime.localIpAddress}"
            ServerLifecycleStatus.STARTING -> "Ouverture des ports en cours…"
            ServerLifecycleStatus.STOPPING -> "Fermeture des connexions…"
            ServerLifecycleStatus.ERROR -> "Le démarrage a échoué"
            ServerLifecycleStatus.STOPPED -> if (missingFolder || missingCredentials) {
                "Complétez la configuration ci-dessous"
            } else {
                "Prêt à partager vos fichiers"
            }
        }
        val heroBorderColor = when (state.runtime.status) {
            ServerLifecycleStatus.RUNNING -> EmeraldActive.copy(alpha = 0.55f)
            ServerLifecycleStatus.ERROR -> CrimsonError.copy(alpha = 0.6f)
            ServerLifecycleStatus.STARTING, ServerLifecycleStatus.STOPPING -> AmberWarn.copy(alpha = 0.5f)
            ServerLifecycleStatus.STOPPED -> BorderDark
        }
        val heroGlowColor = when (state.runtime.status) {
            ServerLifecycleStatus.RUNNING -> EmeraldActive.copy(alpha = 0.10f)
            ServerLifecycleStatus.ERROR -> CrimsonError.copy(alpha = 0.10f)
            ServerLifecycleStatus.STARTING, ServerLifecycleStatus.STOPPING -> AmberWarn.copy(alpha = 0.08f)
            ServerLifecycleStatus.STOPPED -> SkyAccent.copy(alpha = 0.05f)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, heroBorderColor),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(heroGlowColor, Color.Transparent)
                        )
                    )
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PulsingStatusDot(
                                color = statusColor,
                                pulsing = state.runtime.status == ServerLifecycleStatus.RUNNING ||
                                    state.runtime.status == ServerLifecycleStatus.STARTING
                            )
                            Text(
                                text = "CONSOLE SERVEUR",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    // Adresse IP locale : appui pour copier, icône pour actualiser
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceRecessedDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(state.runtime.localIpAddress))
                                copiedIp = true
                            }
                            .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (copiedIp) "IP COPIÉE" else "IP LOCALE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copiedIp) EmeraldActive else TextMuted
                            )
                            Text(
                                text = state.runtime.localIpAddress,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = SkyAccent
                            )
                        }
                        IconButton(
                            onClick = onRefreshIp,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Actualiser l'IP",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Télémétrie temps réel : composable isolé pour ne pas recomposer la carte
                // ni le QR Code à chaque tick de débit.
                TelemetrySection(telemetryFlow = telemetryFlow)

                state.runtime.lastError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CrimsonSoft)
                            .border(1.dp, CrimsonError.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = CrimsonError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = err,
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Bouton principal Démarrer / Arrêter
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = if (isRunning) onStop else onStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) CrimsonError else EmeraldActive,
                            contentColor = CanvasDark
                        )
                    ) {
                        Icon(
                            imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isRunning) "Arrêter le serveur" else "Démarrer le serveur",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (isRunning) {
                            "Le service reste actif en arrière-plan, écran éteint."
                        } else {
                            "Serveur local chiffré · Aucun compte cloud requis"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Checklist de configuration rapide (uniquement si quelque chose manque)
        if (!isRunning && (missingFolder || missingCredentials)) {
            ProCard(
                containerColor = SurfaceDark,
                borderColor = AmberWarn.copy(alpha = 0.35f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AmberWarn.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = AmberWarn,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Terminez la configuration",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "$missingSteps étape${if (missingSteps > 1) "s" else ""} avant de pouvoir démarrer le serveur",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                if (missingFolder) {
                    SetupActionRow(
                        icon = Icons.Default.FolderOpen,
                        title = "Choisir le dossier partagé",
                        subtitle = "Aucun dossier Android sélectionné",
                        onClick = onNavigateToStorage
                    )
                }
                if (missingCredentials) {
                    SetupActionRow(
                        icon = Icons.Default.Lock,
                        title = "Définir un mot de passe ou une clé SSH",
                        subtitle = "Authentification obligatoire pour la sécurité",
                        onClick = onNavigateToSecurity
                    )
                }
            }
        }

        // 3. Connexion rapide multi-protocoles + QR Code
        if (state.config.hasAnyProtocolEnabled) {
            val primaryLabel = when {
                state.config.sftpEnabled -> "SFTP"
                state.config.ftpsEnabled -> "FTPS"
                else -> "FTP"
            }
            val primaryUri = when {
                state.config.sftpEnabled -> "sftp://${state.username}@${state.runtime.localIpAddress}:${state.config.sftpPort}"
                state.config.ftpsEnabled -> "ftps://${state.username}@${state.runtime.localIpAddress}:${state.config.ftpsPort}"
                else -> "ftp://${state.username}@${state.runtime.localIpAddress}:${state.config.ftpPort}"
            }
            val quickCmd = if (state.config.sftpEnabled) {
                "sftp -P ${state.config.sftpPort} ${state.username}@${state.runtime.localIpAddress}"
            } else {
                primaryUri
            }

            ProCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SkyAccent.copy(alpha = 0.11f))
                            .border(1.dp, SkyAccent.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            tint = SkyAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Accès client rapide",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "WinSCP · FileZilla · OpenSSH",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SkySoft)
                            .border(1.dp, SkyAccent.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                            .clickable { qrDialogTarget = primaryLabel to primaryUri }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "Afficher le QR Code",
                            tint = SkyAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "QR",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SkyAccent
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceRecessedDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(quickCmd))
                            copiedSftpCmd = true
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "COMMANDE DE CONNEXION",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Icon(
                            imageVector = if (copiedSftpCmd) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copier la commande de connexion",
                            tint = if (copiedSftpCmd) EmeraldActive else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = quickCmd,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = SkyAccent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "Utilisateur : ${state.username} · Dossier : ${state.config.sharedFolderName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 4. Protocoles réseau (une tuile par protocole)
        ProCard {
            ProSectionHeader(
                title = "Protocoles réseau",
                subtitle = if (isRunning) "Arrêtez le serveur pour modifier" else "Activez les services souhaités",
                icon = Icons.Default.Dns,
                iconTint = SkyAccent
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProtocolTile(
                    name = "SFTP",
                    tag = "SSHv2 chiffré",
                    portText = "Port ${state.config.sftpPort}",
                    activeInRuntime = state.runtime.sftpActive,
                    checked = state.config.sftpEnabled,
                    enabled = !isRunning,
                    accentColor = EmeraldActive,
                    onCheckedChange = onToggleSftp
                )

                ProtocolTile(
                    name = "FTPS",
                    tag = state.config.ftpsMode.label,
                    portText = "Port ${state.config.ftpsPort}",
                    activeInRuntime = state.runtime.ftpsActive,
                    checked = state.config.ftpsEnabled,
                    enabled = !isRunning,
                    accentColor = SkyAccent,
                    onCheckedChange = onToggleFtps,
                    extraContent = if (state.config.ftpsEnabled) {
                        {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProSegmentedBar(
                                    options = listOf(
                                        FtpsMode.EXPLICIT to "Explicite",
                                        FtpsMode.IMPLICIT to "Implicite"
                                    ),
                                    selected = state.config.ftpsMode,
                                    onSelect = onSetFtpsMode,
                                    enabled = !isRunning
                                )
                                Text(
                                    text = if (state.config.ftpsMode == FtpsMode.EXPLICIT) {
                                        "Explicite : chiffrement après la négociation AUTH TLS (recommandé)."
                                    } else {
                                        "Implicite : TLS dès l'ouverture du port (clients compatibles)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    } else {
                        null
                    }
                )

                ProtocolTile(
                    name = "FTP",
                    tag = if (state.config.ftpEnabled) "Non chiffré · réseau local uniquement" else "Désactivé par défaut",
                    portText = "Port ${state.config.ftpPort}",
                    activeInRuntime = state.runtime.ftpActive,
                    checked = state.config.ftpEnabled,
                    enabled = !isRunning,
                    accentColor = AmberWarn,
                    isWarning = state.config.ftpEnabled,
                    onCheckedChange = onRequestToggleFtp
                )
            }
        }

        // 5. Automatisation, découverte mDNS & performance
        ProCard {
            ProSectionHeader(
                title = "Automatisation & performance",
                subtitle = "mDNS · télémétrie adaptative · arrêt auto",
                icon = Icons.Default.Bolt,
                iconTint = EmeraldActive
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProToggleTile(
                    title = "Découverte mDNS / Bonjour",
                    subtitle = "Annonce SFTP/FTPS automatiquement sur le Wi-Fi local",
                    checked = state.config.mdnsDiscoveryEnabled,
                    enabled = !isRunning,
                    accent = SkyAccent,
                    onCheckedChange = onSetMdnsDiscovery
                )

                ProToggleTile(
                    title = "Maintien actif (CPU)",
                    subtitle = "Empêche la veille du CPU écran éteint (WakeLock partiel)",
                    checked = state.config.keepAwakeDuringTransfers,
                    enabled = !isRunning,
                    accent = EmeraldActive,
                    onCheckedChange = onSetKeepAwake
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceRecessedDark,
                    border = BorderStroke(1.dp, BorderSubtleDark),
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Arrêt automatique",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Sans connexion active, pendant",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        ProSegmentedBar(
                            options = listOf(
                                0 to "Jamais",
                                15 to "15 min",
                                30 to "30 min",
                                60 to "60 min"
                            ),
                            selected = state.config.idleAutoStopMinutes,
                            onSelect = onSetIdleAutoStopMinutes
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmberWarn.copy(alpha = 0.07f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = AmberWarn,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Astuce : ajoutez la tuile « Nocturne » dans les Paramètres rapides Android pour démarrer le serveur en 1 geste.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // 6. Réglages avancés des ports (accordéon propre)
        ProCard {
            val chevronRotation by animateFloatAsState(
                targetValue = if (portsExpanded) 180f else 0f,
                label = "portsChevron"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { portsExpanded = !portsExpanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceRecessedDark)
                        .border(1.dp, BorderSubtleDark, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = if (portsExpanded) SkyAccent else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configuration des ports",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "SFTP ${state.config.sftpPort} · FTPS ${state.config.ftpsPort} · FTP ${state.config.ftpPort}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Plage passive ${state.config.passivePortStart} – ${state.config.passivePortEnd}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceRecessedDark),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = if (portsExpanded) "Replier les ports" else "Déplier les ports",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp).rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(visible = portsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProDivider()

                    Text(
                        text = "PORTS D'ÉCOUTE",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sftpPortText,
                            onValueChange = { sftpPortText = it.filter(Char::isDigit) },
                            label = { Text("SFTP") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = ftpsPortText,
                            onValueChange = { ftpsPortText = it.filter(Char::isDigit) },
                            label = { Text("FTPS") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = ftpPortText,
                            onValueChange = { ftpPortText = it.filter(Char::isDigit) },
                            label = { Text("FTP") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Text(
                        text = "PLAGE PASSIVE (FTP / FTPS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = passiveStartText,
                            onValueChange = { passiveStartText = it.filter(Char::isDigit) },
                            label = { Text("Passif min") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = passiveEndText,
                            onValueChange = { passiveEndText = it.filter(Char::isDigit) },
                            label = { Text("Passif max") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    ProToggleTile(
                        title = "Mode actif FTP / FTPS",
                        subtitle = "Désactivé recommandé derrière un NAT Wi-Fi",
                        checked = state.config.activeModeEnabled,
                        enabled = !isRunning,
                        accent = SkyAccent,
                        onCheckedChange = onSetActiveMode
                    )

                    Button(
                        onClick = {
                            onSavePorts(
                                sftpPortText.toIntOrNull() ?: 2222,
                                ftpsPortText.toIntOrNull() ?: 2121,
                                ftpPortText.toIntOrNull() ?: 2122,
                                passiveStartText.toIntOrNull() ?: 50000,
                                passiveEndText.toIntOrNull() ?: 50050
                            )
                            portsExpanded = false
                        },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SkyAccent,
                            contentColor = CanvasDark
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Enregistrer les ports", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun TelemetrySection(telemetryFlow: StateFlow<LiveTelemetryUi>) {
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Télémétrie temps réel (3 tuiles compactes, sans icônes pour rester lisibles à 360 dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryTile(
                label = "Clients",
                value = telemetry.activeConnections.toString(),
                accent = if (telemetry.activeConnections > 0) EmeraldActive else TextPrimary,
                modifier = Modifier.weight(1f)
            )
            TelemetryTile(
                label = "Réception",
                value = Formatters.formatSpeed(telemetry.uploadBytesPerSecond),
                accent = SkyAccent,
                modifier = Modifier.weight(1f)
            )
            TelemetryTile(
                label = "Envoi",
                value = Formatters.formatSpeed(telemetry.downloadBytesPerSecond),
                accent = TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        if (telemetry.totalBytesTransferred > 0L) {
            Text(
                text = "Volume cumulé cette session : ${Formatters.formatBytes(telemetry.totalBytesTransferred)}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun PulsingStatusDot(
    color: Color,
    pulsing: Boolean
) {
    val transition = rememberInfiniteTransition(label = "statusPulse")
    val pulseAlpha = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    // Lecture de l'animation dans la phase de dessin : aucune recomposition par image.
    Box(
        modifier = Modifier
            .size(16.dp)
            .drawBehind {
                val haloAlpha = if (pulsing) pulseAlpha.value * 0.35f else 0.12f
                drawCircle(color = color.copy(alpha = haloAlpha), radius = 7.dp.toPx())
                drawCircle(color = color, radius = 3.5.dp.toPx())
            }
    )
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceRecessedDark)
            .border(1.dp, BorderSubtleDark, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SetupActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceRecessedDark)
            .border(1.dp, AmberWarn.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(AmberWarn.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AmberWarn,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = AmberWarn,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ProtocolTile(
    name: String,
    tag: String,
    portText: String,
    activeInRuntime: Boolean,
    checked: Boolean,
    enabled: Boolean,
    accentColor: Color,
    isWarning: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceRecessedDark,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                activeInRuntime -> accentColor.copy(alpha = 0.55f)
                checked -> accentColor.copy(alpha = 0.28f)
                else -> BorderSubtleDark
            }
        ),
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            if (checked) accentColor.copy(alpha = 0.14f) else SurfaceElevatedDark.copy(alpha = 0.55f)
                        )
                        .border(
                            1.dp,
                            if (checked) accentColor.copy(alpha = 0.30f) else BorderSubtleDark,
                            RoundedCornerShape(13.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isWarning) Icons.Default.Warning else Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (checked) accentColor else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (checked) TextPrimary else TextSecondary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceElevatedDark.copy(alpha = 0.7f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = portText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeInRuntime) EmeraldActive else TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeInRuntime) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldActive)
                            )
                        }
                        Text(
                            text = if (activeInRuntime) "En écoute · $tag" else tag,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                activeInRuntime -> EmeraldActive
                                isWarning -> AmberWarn
                                else -> TextSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = checked,
                    enabled = enabled,
                    colors = proSwitchColors(accentColor),
                    onCheckedChange = onCheckedChange
                )
            }

            if (extraContent != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp)
                        .height(1.dp)
                        .background(BorderSubtleDark)
                )
                Spacer(Modifier.height(10.dp))
                Column(modifier = Modifier.fillMaxWidth().padding(end = 4.dp)) {
                    extraContent()
                }
            }
        }
    }
}
