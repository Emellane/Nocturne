package com.droidserver.pro.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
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
import com.droidserver.pro.domain.model.FtpsMode
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.presentation.MainUiState
import com.droidserver.pro.presentation.components.ProCard
import com.droidserver.pro.presentation.components.ProDivider
import com.droidserver.pro.presentation.components.ProSectionHeader
import com.droidserver.pro.presentation.components.ProSegmentedBar
import com.droidserver.pro.presentation.components.QrCodeCanvas
import com.droidserver.pro.presentation.components.proSwitchColors
import com.droidserver.pro.presentation.components.proTextFieldColors
import com.droidserver.pro.presentation.theme.AmberSoft
import com.droidserver.pro.presentation.theme.AmberWarn
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.BorderSubtleDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.CrimsonError
import com.droidserver.pro.presentation.theme.CrimsonSoft
import com.droidserver.pro.presentation.theme.EmeraldActive
import com.droidserver.pro.presentation.theme.EmeraldSoft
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

@Composable
fun DashboardScreen(
    state: MainUiState,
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
        state.runtime.status == ServerLifecycleStatus.STARTING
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Console principale du serveur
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
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val statusColor = when (state.runtime.status) {
                            ServerLifecycleStatus.RUNNING -> EmeraldActive
                            ServerLifecycleStatus.ERROR -> CrimsonError
                            ServerLifecycleStatus.STARTING, ServerLifecycleStatus.STOPPING -> AmberWarn
                            ServerLifecycleStatus.STOPPED -> TextPrimary
                        }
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
                                color = TextMuted
                            )
                        }
                        Text(
                            text = state.runtime.status.label,
                            style = MaterialTheme.typography.headlineLarge,
                            color = statusColor
                        )
                        Text(
                            text = when (state.runtime.status) {
                                ServerLifecycleStatus.RUNNING ->
                                    "En écoute sur ${state.runtime.localIpAddress}"
                                ServerLifecycleStatus.STARTING -> "Ouverture des ports en cours…"
                                ServerLifecycleStatus.STOPPING -> "Fermeture des connexions…"
                                ServerLifecycleStatus.ERROR -> "Le démarrage a échoué"
                                ServerLifecycleStatus.STOPPED -> if (missingFolder || missingCredentials) {
                                    "Complétez la configuration ci-dessous"
                                } else {
                                    "Prêt à partager vos fichiers"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    // Adresse IP locale cliquable pour copier + rafraîchir
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceRecessedDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(state.runtime.localIpAddress))
                                copiedIp = true
                            }
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = if (copiedIp) "IP COPIÉE" else "IP LOCALE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copiedIp) EmeraldActive else TextMuted
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.runtime.localIpAddress,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = SkyAccent
                            )
                            IconButton(
                                onClick = onRefreshIp,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Actualiser l'IP",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Grille de télémétrie temps réel (3 tuiles alignées)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryTile(
                        label = "Clients",
                        value = state.runtime.activeConnections.toString(),
                        accent = if (state.runtime.activeConnections > 0) EmeraldActive else TextPrimary,
                        icon = Icons.Default.Dns,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = "Réception",
                        value = Formatters.formatSpeed(state.runtime.uploadBytesPerSecond),
                        accent = SkyAccent,
                        icon = Icons.Default.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = "Envoi",
                        value = Formatters.formatSpeed(state.runtime.downloadBytesPerSecond),
                        accent = TextPrimary,
                        icon = Icons.Default.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (state.runtime.totalBytesTransferred > 0L) {
                    Text(
                        text = "Volume cumulé cette session : ${Formatters.formatBytes(state.runtime.totalBytesTransferred)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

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
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) CrimsonError else EmeraldActive,
                            contentColor = if (isRunning) Color.White else CanvasDark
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
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Checklist de configuration rapide (uniquement si quelque chose manque)
        if (!isRunning && (missingFolder || missingCredentials)) {
            ProCard(
                containerColor = AmberWarn.copy(alpha = 0.06f),
                borderColor = AmberWarn.copy(alpha = 0.28f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = AmberWarn,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Configuration requise avant démarrage",
                        style = MaterialTheme.typography.titleSmall,
                        color = AmberWarn
                    )
                }
                if (missingFolder) {
                    SetupActionRow(
                        icon = Icons.Default.FolderOpen,
                        title = "Choisir le dossier partagé (SAF)",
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
                ProSectionHeader(
                    title = "Accès client rapide",
                    subtitle = "WinSCP · FileZilla · OpenSSH · QR Code",
                    icon = Icons.Default.Terminal,
                    iconTint = SkyAccent,
                    trailing = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(SkySoft)
                                .border(1.dp, SkyAccent.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                                .clickable { qrDialogTarget = primaryLabel to primaryUri }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = "Afficher le QR Code",
                                    tint = SkyAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "QR",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SkyAccent
                                )
                            }
                        }
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceRecessedDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(quickCmd))
                            copiedSftpCmd = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = quickCmd,
                        style = MaterialTheme.typography.labelMedium,
                        color = SkyAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (copiedSftpCmd) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copier la commande de connexion",
                        tint = if (copiedSftpCmd) EmeraldActive else TextSecondary,
                        modifier = Modifier.size(18.dp)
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

        // 4. Protocoles réseau
        ProCard {
            ProSectionHeader(
                title = "Protocoles réseau",
                subtitle = if (isRunning) "Arrêtez le serveur pour modifier" else "Activez les services souhaités",
                icon = Icons.Default.Dns,
                iconTint = SkyAccent
            )

            ProtocolRowItem(
                name = "SFTP",
                tag = "SSHv2 chiffré",
                portText = "Port ${state.config.sftpPort}",
                activeInRuntime = state.runtime.sftpStatus.active,
                checked = state.config.sftpEnabled,
                enabled = !isRunning,
                accentColor = EmeraldActive,
                onCheckedChange = onToggleSftp
            )

            ProDivider()

            ProtocolRowItem(
                name = "FTPS",
                tag = state.config.ftpsMode.label,
                portText = "Port ${state.config.ftpsPort}",
                activeInRuntime = state.runtime.ftpsStatus.active,
                checked = state.config.ftpsEnabled,
                enabled = !isRunning,
                accentColor = SkyAccent,
                onCheckedChange = onToggleFtps
            )

            AnimatedVisibility(visible = state.config.ftpsEnabled) {
                ProSegmentedBar(
                    options = listOf(
                        FtpsMode.EXPLICIT to "Explicite (AUTH TLS)",
                        FtpsMode.IMPLICIT to "Implicite (TLS direct)"
                    ),
                    selected = state.config.ftpsMode,
                    onSelect = onSetFtpsMode,
                    enabled = !isRunning,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            ProDivider()

            ProtocolRowItem(
                name = "FTP",
                tag = if (state.config.ftpEnabled) "Non chiffré · Réseau local uniquement" else "Désactivé par défaut",
                portText = "Port ${state.config.ftpPort}",
                activeInRuntime = state.runtime.ftpStatus.active,
                checked = state.config.ftpEnabled,
                enabled = !isRunning,
                accentColor = AmberWarn,
                isWarning = state.config.ftpEnabled,
                onCheckedChange = onRequestToggleFtp
            )
        }

        // 4B. Automatisation, découverte mDNS & performance Wi-Fi
        ProCard {
            ProSectionHeader(
                title = "Automatisation & Performance",
                subtitle = "mDNS · Wi-Fi faible latence · Arrêt auto",
                icon = Icons.Default.Bolt,
                iconTint = EmeraldActive
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Découverte réseau mDNS / Bonjour",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Annonce SFTP/FTPS automatiquement sur le Wi-Fi local",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = state.config.mdnsDiscoveryEnabled,
                    enabled = !isRunning,
                    colors = proSwitchColors(SkyAccent),
                    onCheckedChange = onSetMdnsDiscovery
                )
            }

            ProDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Maintien CPU + Wi-Fi haute performance",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Évite les coupures écran éteint (WakeLock + WifiLock)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = state.config.keepAwakeDuringTransfers,
                    enabled = !isRunning,
                    colors = proSwitchColors(EmeraldActive),
                    onCheckedChange = onSetKeepAwake
                )
            }

            ProDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Arrêt automatique sans connexion active",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceRecessedDark)
                    .border(1.dp, BorderSubtleDark, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = AmberWarn,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Astuce : ajoutez la tuile « Nocturne » dans les Paramètres Rapides Android pour démarrer le serveur en 1 geste.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // 5. Réglages avancés des ports (Accordéon propre)
        ProCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { portsExpanded = !portsExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ProSectionHeader(
                    title = "Configuration des ports",
                    subtitle = "SFTP ${state.config.sftpPort} · FTPS ${state.config.ftpsPort} · Passif ${state.config.passivePortStart}-${state.config.passivePortEnd}",
                    icon = Icons.Default.Tune,
                    iconTint = TextSecondary,
                    trailing = {
                        Icon(
                            imageVector = if (portsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Déplier les ports",
                            tint = TextSecondary
                        )
                    }
                )
            }

            AnimatedVisibility(visible = portsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProDivider()

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sftpPortText,
                            onValueChange = { sftpPortText = it.filter(Char::isDigit) },
                            label = { Text("SFTP") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(10.dp),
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
                            shape = RoundedCornerShape(10.dp),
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
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = passiveStartText,
                            onValueChange = { passiveStartText = it.filter(Char::isDigit) },
                            label = { Text("Passif min") },
                            enabled = !isRunning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(10.dp),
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
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mode actif FTP / FTPS", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Désactivé recommandé derrière un NAT Wi-Fi", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(
                            checked = state.config.activeModeEnabled,
                            enabled = !isRunning,
                            colors = proSwitchColors(SkyAccent),
                            onCheckedChange = onSetActiveMode
                        )
                    }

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
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SkyAccent,
                            contentColor = CanvasDark
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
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
private fun PulsingStatusDot(
    color: Color,
    pulsing: Boolean
) {
    val transition = rememberInfiniteTransition(label = "statusPulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = Modifier.size(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = if (pulsing) pulseAlpha * 0.35f else 0.12f))
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceRecessedDark)
            .border(1.dp, BorderDark.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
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
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceRecessedDark.copy(alpha = 0.85f))
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AmberWarn.copy(alpha = 0.10f))
                    .border(1.dp, AmberWarn.copy(alpha = 0.25f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AmberWarn,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = AmberWarn
        )
    }
}

@Composable
private fun ProtocolRowItem(
    name: String,
    tag: String,
    portText: String,
    activeInRuntime: Boolean,
    checked: Boolean,
    enabled: Boolean,
    accentColor: Color,
    isWarning: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (checked) accentColor.copy(alpha = 0.12f) else SurfaceRecessedDark
                    )
                    .border(
                        1.dp,
                        if (checked) accentColor.copy(alpha = 0.30f) else BorderDark,
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isWarning) Icons.Default.Warning else Icons.Default.Shield,
                    contentDescription = null,
                    tint = if (checked) accentColor else TextMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceRecessedDark)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = portText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeInRuntime) EmeraldActive else TextMuted
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (activeInRuntime) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(EmeraldActive)
                        )
                    }
                    Text(
                        text = if (activeInRuntime) "En écoute · $tag" else tag,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isWarning) AmberWarn else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            colors = proSwitchColors(accentColor),
            onCheckedChange = onCheckedChange
        )
    }
}
