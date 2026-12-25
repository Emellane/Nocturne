// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.domain.model.ServerLogEntry
import com.droidserver.pro.presentation.MainUiState
import com.droidserver.pro.presentation.components.ProCard
import com.droidserver.pro.presentation.components.ProEmptyState
import com.droidserver.pro.presentation.components.ProSegmentedBar
import com.droidserver.pro.presentation.components.proOutlinedButtonColors
import com.droidserver.pro.presentation.components.proTextFieldColors
import com.droidserver.pro.presentation.theme.AmberSoft
import com.droidserver.pro.presentation.theme.AmberWarn
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.BorderSubtleDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.CrimsonError
import com.droidserver.pro.presentation.theme.CrimsonSoft
import com.droidserver.pro.presentation.theme.SkyAccent
import com.droidserver.pro.presentation.theme.SkySoft
import com.droidserver.pro.presentation.theme.SurfaceDark
import com.droidserver.pro.presentation.theme.SurfaceElevatedDark
import com.droidserver.pro.presentation.theme.TextMuted
import com.droidserver.pro.presentation.theme.TextPrimary
import com.droidserver.pro.presentation.theme.TextSecondary
import com.droidserver.pro.presentation.util.Formatters

@Composable
fun LogsScreen(
    state: MainUiState,
    onClearLogs: () -> Unit
) {
    var selectedLevel by remember { mutableStateOf<LogLevel?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(state.logs, selectedLevel, searchQuery) {
        val q = searchQuery.trim().lowercase()
        state.logs.filter { entry ->
            val levelOk = selectedLevel == null || entry.level == selectedLevel
            val queryOk = q.isEmpty() ||
                entry.message.lowercase().contains(q) ||
                entry.clientIp?.lowercase()?.contains(q) == true ||
                entry.protocol?.displayName?.lowercase()?.contains(q) == true
            levelOk && queryOk
        }
    }

    // Confirmation avant d'effacer tout l'historique (action irréversible)
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = SurfaceElevatedDark,
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CrimsonError) },
            title = { Text("Effacer tout le journal ?", color = TextPrimary) },
            text = {
                Text(
                    "Les ${state.logs.size} entrée(s) enregistrée(s) seront définitivement supprimées. Cette action est irréversible.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearLogs()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonError,
                        contentColor = CanvasDark
                    )
                ) {
                    Text("Effacer", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // En-tête compact : identité de l'écran, compteur et action d'effacement protégée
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
                    text = "Journal d'activité",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("${filtered.size} entrée${if (filtered.size > 1) "s" else ""} affichée${if (filtered.size > 1) "s" else ""}")
                        if (filtered.size != state.logs.size) append(" sur ${state.logs.size}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = { showClearConfirm = true },
                enabled = state.logs.isNotEmpty(),
                border = BorderStroke(1.dp, BorderDark),
                colors = proOutlinedButtonColors(),
                contentPadding = PaddingValues(horizontal = 10.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = if (state.logs.isNotEmpty()) CrimsonError else TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Effacer",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.logs.isNotEmpty()) TextPrimary else TextMuted,
                    maxLines = 1
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Filtrer par IP, protocole ou message...", color = TextMuted) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Effacer la recherche", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            colors = proTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        ProSegmentedBar(
            options = listOf(
                null to "Tous",
                LogLevel.SECURITY to "Sécurité",
                LogLevel.WARN to "Alertes",
                LogLevel.ERROR to "Erreurs"
            ),
            selected = selectedLevel,
            onSelect = { selectedLevel = it }
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ProCard {
                    ProEmptyState(
                        icon = if (state.logs.isEmpty()) Icons.Default.Terminal else Icons.Default.Search,
                        title = if (state.logs.isEmpty()) "Aucun événement" else "Aucune correspondance",
                        subtitle = if (state.logs.isEmpty())
                            "Démarrez le serveur pour suivre les connexions et la sécurité en direct."
                        else
                            "Aucune entrée ne correspond aux filtres sélectionnés."
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { _, entry ->
                    LogEntryCard(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(entry: ServerLogEntry) {
    val levelColor = when (entry.level) {
        LogLevel.INFO -> SkyAccent
        LogLevel.WARN -> AmberWarn
        LogLevel.ERROR, LogLevel.SECURITY -> CrimsonError
    }
    val levelBackground = when (entry.level) {
        LogLevel.INFO -> SkySoft
        LogLevel.WARN -> AmberSoft
        LogLevel.ERROR, LogLevel.SECURITY -> CrimsonSoft
    }
    val meta = buildString {
        append(entry.level.label)
        entry.protocol?.let { append(" · ${it.displayName}") }
        entry.clientIp?.let { append(" · $it") }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtleDark),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .background(levelBackground)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(levelColor)
                    )
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = levelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = Formatters.formatTime(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                    maxLines = 1
                )
            }
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}
