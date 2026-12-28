// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidserver.pro.presentation.MainUiState
import com.droidserver.pro.presentation.components.ProCard
import com.droidserver.pro.presentation.components.ProDivider
import com.droidserver.pro.presentation.components.ProEmptyState
import com.droidserver.pro.presentation.components.ProSectionHeader
import com.droidserver.pro.presentation.components.ProSegmentedBar
import com.droidserver.pro.presentation.components.ProToggleTile
import com.droidserver.pro.presentation.components.proOutlinedButtonColors
import com.droidserver.pro.presentation.components.proTextFieldColors
import com.droidserver.pro.presentation.theme.AmberSoft
import com.droidserver.pro.presentation.theme.AmberWarn
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.BorderSubtleDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.CrimsonError
import com.droidserver.pro.presentation.theme.EmeraldActive
import com.droidserver.pro.presentation.theme.EmeraldSoft
import com.droidserver.pro.presentation.theme.SkyAccent
import com.droidserver.pro.presentation.theme.SurfaceRecessedDark
import com.droidserver.pro.presentation.theme.TextMuted
import com.droidserver.pro.presentation.theme.TextPrimary
import com.droidserver.pro.presentation.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun SecurityScreen(
    state: MainUiState,
    onSaveCredentials: (String, String) -> Unit,
    onGeneratePassword: () -> String,
    onAddPublicKey: (String, String) -> Unit,
    onPickPublicKeyFile: () -> Unit,
    onRemovePublicKey: (String) -> Unit,
    onRegenerateHostKey: () -> Unit,
    onPickCustomPkcs12: () -> Unit,
    onResetManagedCert: () -> Unit,
    onUpdateSecurityLimits: (Int, Int, Int, Boolean, Boolean) -> Unit,
    onResetBlockedIps: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    var usernameText by remember(state.username) { mutableStateOf(state.username) }
    var passwordText by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var copiedFingerprint by remember { mutableStateOf(false) }

    var keyLabelText by remember { mutableStateOf("") }
    var keyValueText by remember { mutableStateOf("") }

    var maxConnText by remember(state.config.maxConcurrentConnections) {
        mutableStateOf(state.config.maxConcurrentConnections.toString())
    }
    var maxFailText by remember(state.config.maxFailedAttempts) {
        mutableStateOf(state.config.maxFailedAttempts.toString())
    }
    var lockoutText by remember(state.config.lockoutDurationSeconds) {
        mutableStateOf(state.config.lockoutDurationSeconds.toString())
    }
    var allowPwd by remember(state.config.allowPasswordAuth) {
        mutableStateOf(state.config.allowPasswordAuth)
    }
    var allowPubKey by remember(state.config.allowPublicKeyAuth) {
        mutableStateOf(state.config.allowPublicKeyAuth)
    }

    LaunchedEffect(copiedFingerprint) {
        if (copiedFingerprint) {
            delay(1500L)
            copiedFingerprint = false
        }
    }

    LaunchedEffect(state.credentialsSavedTick) {
        // Ne vider le champ qu'après un enregistrement réussi : un mot de passe invalide
        // ou une erreur d'écriture ne doit pas effacer la saisie de l'utilisateur.
        if (state.credentialsSavedTick > 0) {
            passwordText = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Organisation claire en 3 panneaux dédiés
        ProSegmentedBar(
            options = listOf(
                0 to "Accès",
                1 to "Clés & TLS",
                2 to "Protection"
            ),
            selected = subTab,
            onSelect = { subTab = it }
        )

        when (subTab) {
            0 -> {
                // Identifiants PBKDF2
                ProCard {
                    ProSectionHeader(
                        title = "Identifiants d'accès",
                        subtitle = "Hachage PBKDF2-HMAC-SHA256 · Android Keystore",
                        icon = Icons.Default.Lock,
                        iconTint = if (state.hasPasswordConfigured) EmeraldActive else AmberWarn
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (state.hasPasswordConfigured) EmeraldSoft else AmberSoft)
                            .border(
                                1.dp,
                                if (state.hasPasswordConfigured) EmeraldActive.copy(alpha = 0.35f)
                                else AmberWarn.copy(alpha = 0.4f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (state.hasPasswordConfigured) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (state.hasPasswordConfigured) EmeraldActive else AmberWarn,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (state.hasPasswordConfigured)
                                "Mot de passe chiffré actif. Saisissez-en un nouveau uniquement pour le changer."
                            else
                                "Aucun mot de passe défini. Créez un mot de passe fort (8+ caractères) ou ajoutez une clé SSH.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }

                    OutlinedTextField(
                        value = usernameText,
                        onValueChange = { usernameText = it },
                        label = { Text("Nom d'utilisateur") },
                        singleLine = true,
                        colors = proTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = { passwordText = it },
                        label = { Text("Nouveau mot de passe (min. 8 car.)") },
                        singleLine = true,
                        colors = proTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (passwordText.isNotEmpty()) {
                                    IconButton(onClick = { clipboard.setText(AnnotatedString(passwordText)) }) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "Copier le mot de passe",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Afficher/Masquer",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                passwordText = onGeneratePassword()
                                showPassword = true
                            },
                            border = BorderStroke(1.dp, BorderDark),
                            colors = proOutlinedButtonColors(),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Password, contentDescription = null, tint = SkyAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Générer", color = TextPrimary, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onSaveCredentials(usernameText, passwordText)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SkyAccent,
                                contentColor = CanvasDark
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Enregistrer", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                // Méthodes d'authentification (tuiles d'interrupteur)
                ProCard {
                    ProSectionHeader(
                        title = "Méthodes autorisées",
                        subtitle = "Contrôle d'accès SFTP / FTPS / FTP",
                        icon = Icons.Default.Shield,
                        iconTint = SkyAccent
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProToggleTile(
                            title = "Mot de passe",
                            subtitle = "Utilisé par SFTP, FTPS et FTP",
                            checked = allowPwd,
                            accent = SkyAccent,
                            onCheckedChange = {
                                allowPwd = it
                                onUpdateSecurityLimits(
                                    maxConnText.toIntOrNull() ?: 8,
                                    maxFailText.toIntOrNull() ?: 5,
                                    lockoutText.toIntOrNull() ?: 300,
                                    it,
                                    allowPubKey
                                )
                            }
                        )

                        ProToggleTile(
                            title = "Clé publique SSH (SFTP)",
                            subtitle = "Connexion sans mot de passe via Ed25519 / RSA",
                            checked = allowPubKey,
                            accent = EmeraldActive,
                            onCheckedChange = {
                                allowPubKey = it
                                onUpdateSecurityLimits(
                                    maxConnText.toIntOrNull() ?: 8,
                                    maxFailText.toIntOrNull() ?: 5,
                                    lockoutText.toIntOrNull() ?: 300,
                                    allowPwd,
                                    it
                                )
                            }
                        )
                    }
                }
            }

            1 -> {
                // Clés publiques SSH autorisées
                ProCard {
                    ProSectionHeader(
                        title = "Clés publiques SSH",
                        subtitle = "${state.authorizedKeys.size} clé(s) enregistrée(s)",
                        icon = Icons.Default.Key,
                        iconTint = SkyAccent
                    )

                    OutlinedTextField(
                        value = keyLabelText,
                        onValueChange = { keyLabelText = it },
                        label = { Text("Nom de l'appareil (ex: PC Bureau)") },
                        singleLine = true,
                        colors = proTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = keyValueText,
                        onValueChange = { keyValueText = it },
                        label = { Text("Clé publique OpenSSH (ssh-ed25519 / ssh-rsa)") },
                        minLines = 2,
                        maxLines = 4,
                        colors = proTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onPickPublicKeyFile,
                            border = BorderStroke(1.dp, BorderDark),
                            colors = proOutlinedButtonColors(),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = SkyAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer .pub", color = TextPrimary, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onAddPublicKey(keyLabelText, keyValueText)
                                keyLabelText = ""
                                keyValueText = ""
                            },
                            enabled = keyValueText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SkyAccent,
                                contentColor = CanvasDark
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ajouter", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    if (state.authorizedKeys.isEmpty()) {
                        ProEmptyState(
                            icon = Icons.Default.Key,
                            title = "Aucune clé SSH configurée",
                            subtitle = "Collez une clé publique ci-dessus ou importez directement votre fichier id_ed25519.pub / id_rsa.pub."
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.authorizedKeys.forEach { key ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = SurfaceRecessedDark,
                                    border = BorderStroke(1.dp, BorderSubtleDark),
                                    tonalElevation = 0.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(SkyAccent.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Key,
                                                contentDescription = null,
                                                tint = SkyAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = key.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${key.algorithm} · ${key.fingerprintSha256}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemovePublicKey(key.id) },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Supprimer la clé ${key.label}",
                                                tint = CrimsonError,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Clé d'hôte SSH et Certificat TLS FTPS
                ProCard {
                    ProSectionHeader(
                        title = "Clé d'hôte SSH & certificat TLS",
                        subtitle = "Identité cryptographique du serveur",
                        icon = Icons.Default.Shield,
                        iconTint = EmeraldActive
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Empreinte de la clé d'hôte (RSA 3072 bits)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceRecessedDark)
                                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(state.hostKeyFingerprint))
                                    copiedFingerprint = true
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.hostKeyFingerprint.ifBlank { "Génération en cours…" },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = SkyAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (copiedFingerprint) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = "Copier l'empreinte",
                                tint = if (copiedFingerprint) EmeraldActive else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onRegenerateHostKey,
                        border = BorderStroke(1.dp, BorderDark),
                        colors = proOutlinedButtonColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = EmeraldActive,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Régénérer la clé d'hôte SSH", color = TextPrimary, maxLines = 1)
                    }

                    ProDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Certificat FTPS (PKCS#12 · TLS 1.2 / 1.3)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = state.config.customPkcs12Label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }

                    OutlinedButton(
                        onClick = onPickCustomPkcs12,
                        border = BorderStroke(1.dp, BorderDark),
                        colors = proOutlinedButtonColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = SkyAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Importer un certificat .p12", color = TextPrimary, maxLines = 1)
                    }

                    if (state.config.customPkcs12Uri != null) {
                        OutlinedButton(
                            onClick = onResetManagedCert,
                            border = BorderStroke(1.dp, BorderDark),
                            colors = proOutlinedButtonColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = null,
                                tint = AmberWarn,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Revenir au certificat auto-signé", color = TextPrimary, maxLines = 1)
                        }
                    }
                }
            }

            else -> {
                // Protection réseau et limites
                ProCard {
                    ProSectionHeader(
                        title = "Protection anti-force-brute",
                        subtitle = "Limitation des connexions et bannissement IP automatique",
                        icon = Icons.Default.Shield,
                        iconTint = AmberWarn
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxConnText,
                            onValueChange = { maxConnText = it.filter(Char::isDigit) },
                            label = { Text("Clients max") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = maxFailText,
                            onValueChange = { maxFailText = it.filter(Char::isDigit) },
                            label = { Text("Essais max") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = lockoutText,
                            onValueChange = { lockoutText = it.filter(Char::isDigit) },
                            label = { Text("Blocage (s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = proTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceRecessedDark)
                            .border(1.dp, BorderSubtleDark, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = AmberWarn,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Règle appliquée",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = "Après ${maxFailText.ifBlank { "5" }} échecs depuis une même IP, celle-ci est bloquée pendant ${lockoutText.ifBlank { "300" }} s.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onResetBlockedIps,
                            border = BorderStroke(1.dp, BorderDark),
                            colors = proOutlinedButtonColors(),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Débloquer les IP", color = TextPrimary, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onUpdateSecurityLimits(
                                    maxConnText.toIntOrNull() ?: 8,
                                    maxFailText.toIntOrNull() ?: 5,
                                    lockoutText.toIntOrNull() ?: 300,
                                    allowPwd,
                                    allowPubKey
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SkyAccent,
                                contentColor = CanvasDark
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Appliquer", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
    }
}
