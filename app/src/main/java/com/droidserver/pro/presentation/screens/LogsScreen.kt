package com.droidserver.pro.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.droidserver.pro.domain.model.LogLevel
import com.droidserver.pro.presentation.MainUiState
import com.droidserver.pro.presentation.components.ProDivider
import com.droidserver.pro.presentation.components.ProEmptyState
import com.droidserver.pro.presentation.components.ProSectionHeader
import com.droidserver.pro.presentation.components.ProSegmentedBar
import com.droidserver.pro.presentation.components.proTextFieldColors
import com.droidserver.pro.presentation.theme.AmberWarn
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.CrimsonError
import com.droidserver.pro.presentation.theme.SkyAccent
import com.droidserver.pro.presentation.theme.SurfaceRecessedDark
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProSectionHeader(
            title = "Journaux & Audit",
            subtitle = "${filtered.size} entrée(s) affichée(s)",
            icon = Icons.Default.Terminal,
            iconTint = SkyAccent,
            trailing = {
                IconButton(onClick = onClearLogs, enabled = state.logs.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Effacer les journaux",
                        tint = if (state.logs.isNotEmpty()) TextSecondary else TextMuted
                    )
                }
            }
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Filtrer par IP, protocole ou message...", color = TextMuted) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Effacer", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            colors = proTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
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

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceRecessedDark),
            border = BorderStroke(1.dp, BorderDark),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ProEmptyState(
                        icon = Icons.Default.Terminal,
                        title = "Aucun événement",
                        subtitle = if (state.logs.isEmpty())
                            "Démarrez le serveur pour suivre les connexions et la sécurité en direct."
                        else
                            "Aucune entrée ne correspond aux filtres sélectionnés."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { index, entry ->
                        val levelColor = when (entry.level) {
                            LogLevel.INFO -> SkyAccent
                            LogLevel.WARN -> AmberWarn
                            LogLevel.ERROR, LogLevel.SECURITY -> CrimsonError
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(levelColor)
                                    )
                                    Text(
                                        text = buildString {
                                            append(entry.level.label)
                                            entry.protocol?.let { append(" · ${it.displayName}") }
                                            entry.clientIp?.let { append(" · $it") }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = levelColor
                                    )
                                }
                                Text(
                                    text = Formatters.formatTime(entry.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextMuted
                                )
                            }
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                        if (index < filtered.lastIndex) {
                            ProDivider()
                        }
                    }
                }
            }
        }
    }
}
