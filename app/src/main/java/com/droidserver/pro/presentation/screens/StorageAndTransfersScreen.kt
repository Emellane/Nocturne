// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidserver.pro.domain.model.AccessMode
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.domain.model.TransferDirection
import com.droidserver.pro.domain.model.TransferRecord
import com.droidserver.pro.domain.repository.SafEntryInfo
import com.droidserver.pro.presentation.MainUiState
import com.droidserver.pro.presentation.components.ProCard
import com.droidserver.pro.presentation.components.ProEmptyState
import com.droidserver.pro.presentation.components.ProSegmentedBar
import com.droidserver.pro.presentation.components.proTextFieldColors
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

private enum class FileSortMode(val label: String) {
    NAME("Nom (A→Z)"),
    DATE_DESC("Plus récents"),
    SIZE_DESC("Plus volumineux")
}

private enum class TransferFilter(val label: String) {
    ALL("Tous"),
    RECEIVED("Reçus"),
    SENT("Envoyés")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StorageAndTransfersScreen(
    state: MainUiState,
    onPickSharedFolder: () -> Unit,
    onSetAccessMode: (AccessMode) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateInto: (String) -> Unit,
    onRefreshSaf: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onImportFiles: () -> Unit,
    onOpenFile: (Uri, String?) -> Unit,
    onShareFiles: (List<Uri>, String?) -> Unit,
    onRenameEntry: (virtualPath: String, newName: String) -> Unit,
    onDeleteEntry: (virtualPath: String) -> Unit,
    onDeleteEntries: (Set<String>) -> Unit,
    onOpenTransferFile: (TransferRecord) -> Unit,
    onShareTransferFile: (TransferRecord) -> Unit,
    onDeleteTransferFile: (TransferRecord) -> Unit,
    onClearTransfers: () -> Unit
) {
    val isRunning = state.runtime.status == ServerLifecycleStatus.RUNNING
    val hasFolder = !state.config.sharedFolderUri.isNullOrBlank()
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    // États du gestionnaire de fichiers
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(FileSortMode.NAME) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf(setOf<String>()) }
    var displayLimit by remember(state.safCurrentPath) { mutableIntStateOf(150) }

    // Dialogues
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SafEntryInfo?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SafEntryInfo?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var detailsTarget by remember { mutableStateOf<SafEntryInfo?>(null) }
    var deleteTransferTarget by remember { mutableStateOf<TransferRecord?>(null) }

    // Filtre transferts
    var transferFilter by rememberSaveable { mutableStateOf(TransferFilter.ALL) }

    // Réinitialiser la sélection lorsqu'on change de dossier
    LaunchedEffect(state.safCurrentPath) {
        selectedPaths = emptySet()
    }

    val filteredEntries = remember(state.safEntries, searchQuery, sortMode) {
        val q = searchQuery.trim()
        val base = if (q.isEmpty()) {
            state.safEntries
        } else {
            state.safEntries.filter { it.name.contains(q, ignoreCase = true) }
        }
        when (sortMode) {
            FileSortMode.NAME -> base.sortedWith(
                compareByDescending<SafEntryInfo> { it.isDirectory }.thenBy { it.name.lowercase() }
            )
            FileSortMode.DATE_DESC -> base.sortedWith(
                compareByDescending<SafEntryInfo> { it.isDirectory }
                    .thenByDescending { it.lastModifiedMillis }
                    .thenBy { it.name.lowercase() }
            )
            FileSortMode.SIZE_DESC -> base.sortedWith(
                compareByDescending<SafEntryInfo> { it.isDirectory }
                    .thenByDescending { it.sizeBytes }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    val visibleEntries = remember(filteredEntries, displayLimit) {
        filteredEntries.take(displayLimit)
    }

    val filteredTransfers = remember(state.transfers, transferFilter) {
        when (transferFilter) {
            TransferFilter.ALL -> state.transfers
            TransferFilter.RECEIVED -> state.transfers.filter { it.direction == TransferDirection.UPLOAD }
            TransferFilter.SENT -> state.transfers.filter { it.direction == TransferDirection.DOWNLOAD }
        }
    }

    val inSelectionMode = selectedPaths.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 4.dp)
    ) {
        item(key = "shared-folder") {
            // 1. Carte compacte : dossier partagé SAF
            ProCard(
                containerColor = SurfaceDark,
                borderColor = BorderSubtleDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background((if (hasFolder) EmeraldActive else AmberWarn).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = if (hasFolder) EmeraldActive else AmberWarn,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "Dossier partagé",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (hasFolder) state.config.sharedFolderName else "Aucun dossier sélectionné",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (hasFolder) SkyAccent else AmberWarn,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = (if (hasFolder) EmeraldActive else AmberWarn).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(
                            1.dp,
                            (if (hasFolder) EmeraldActive else AmberWarn).copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = if (hasFolder) "Actif" else "À définir",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasFolder) EmeraldActive else AmberWarn,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                ProSegmentedBar(
                    options = listOf(
                        AccessMode.READ_WRITE to "Lecture & écriture",
                        AccessMode.READ_ONLY to "Lecture seule"
                    ),
                    selected = state.config.accessMode,
                    onSelect = onSetAccessMode
                )

                Button(
                    onClick = onPickSharedFolder,
                    enabled = !isRunning,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SkyAccent,
                        contentColor = CanvasDark
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasFolder) "Changer le dossier" else "Choisir un dossier",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        item(key = "subtab-selector") {
            // 2. Sélecteur Fichiers / Transferts
            ProSegmentedBar(
                options = listOf(
                    0 to "Fichiers (${state.safEntries.size})",
                    1 to "Transferts (${state.transfers.size})"
                ),
                selected = subTab,
                onSelect = { subTab = it }
            )
        }

        if (subTab == 0) {
            if (!hasFolder) {
                item(key = "files-no-folder") {
                    ProCard {
                        ProEmptyState(
                            icon = Icons.Default.FolderOpen,
                            title = "Aucun dossier sélectionné",
                            subtitle = "Choisissez un dossier avec le bouton ci-dessus pour parcourir et gérer vos fichiers."
                        )
                    }
                }
            } else {
                item(key = "files-toolbar") {
                    // Barre d'outils du gestionnaire de fichiers
                    ProCard {
                        if (inSelectionMode) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SkySoft)
                                    .border(1.dp, SkyAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { selectedPaths = emptySet() },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Annuler la sélection",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${selectedPaths.size} sélectionné${if (selectedPaths.size > 1) "s" else ""}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val all = filteredEntries.map { it.virtualPath }.toSet()
                                        selectedPaths = if (selectedPaths.size == all.size) emptySet() else all
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Default.SelectAll,
                                        contentDescription = "Tout sélectionner",
                                        tint = SkyAccent,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                val selectedFiles = state.safEntries.filter {
                                    !it.isDirectory && it.virtualPath in selectedPaths
                                }
                                if (selectedFiles.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            onShareFiles(
                                                selectedFiles.map { it.uri },
                                                if (selectedFiles.size == 1) selectedFiles.first().mimeType else "*/*"
                                            )
                                        },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Share,
                                            contentDescription = "Partager",
                                            tint = EmeraldActive,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showBatchDeleteConfirm = true },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Supprimer la sélection",
                                        tint = CrimsonError,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Emplacement",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (state.safCurrentPath != "/") {
                                            IconButton(
                                                onClick = onNavigateUp,
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = "Dossier parent",
                                                    tint = SkyAccent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = state.safCurrentPath,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = SkyAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box {
                                        IconButton(
                                            onClick = { showSortMenu = true },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(SurfaceRecessedDark)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Sort,
                                                contentDescription = "Trier",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showSortMenu,
                                            onDismissRequest = { showSortMenu = false },
                                            containerColor = SurfaceElevatedDark
                                        ) {
                                            FileSortMode.entries.forEach { mode ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = mode.label,
                                                            color = if (sortMode == mode) SkyAccent else TextPrimary,
                                                            fontWeight = if (sortMode == mode) FontWeight.SemiBold else FontWeight.Normal
                                                        )
                                                    },
                                                    onClick = {
                                                        sortMode = mode
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = onRefreshSaf,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SurfaceRecessedDark)
                                    ) {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = "Actualiser",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Actions rapides
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        newFolderName = ""
                                        showNewFolderDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SkyAccent.copy(alpha = 0.30f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = SkySoft,
                                        contentColor = TextPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CreateNewFolder,
                                        contentDescription = null,
                                        tint = SkyAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = "Nouveau dossier",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = onImportFiles,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.30f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = EmeraldSoft,
                                        contentColor = TextPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(
                                        Icons.Default.UploadFile,
                                        contentDescription = null,
                                        tint = EmeraldActive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = "Importer",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        "Rechercher dans ce dossier...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Effacer",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = proTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (filteredEntries.isEmpty()) {
                    item(key = "files-empty") {
                        ProCard {
                            ProEmptyState(
                                icon = if (searchQuery.isNotBlank()) Icons.Default.Search else Icons.Default.Folder,
                                title = if (searchQuery.isNotBlank()) "Aucun résultat" else "Dossier vide",
                                subtitle = if (searchQuery.isNotBlank()) {
                                    "Aucun élément ne correspond à « $searchQuery »."
                                } else {
                                    "Importez des fichiers ou envoyez-en via SFTP, FTPS ou FTP."
                                }
                            )
                        }
                    }
                } else {
                    items(
                        items = visibleEntries,
                        key = { it.virtualPath }
                    ) { entry ->
                        val isSelected = entry.virtualPath in selectedPaths
                        var menuExpanded by remember(entry.virtualPath) { mutableStateOf(false) }
                        val (iconVector, iconColor) = resolveFileIconAndColor(entry)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectionMode) {
                                            selectedPaths = if (isSelected) {
                                                selectedPaths - entry.virtualPath
                                            } else {
                                                selectedPaths + entry.virtualPath
                                            }
                                        } else if (entry.isDirectory) {
                                            onNavigateInto(entry.name)
                                        } else {
                                            onOpenFile(entry.uri, entry.mimeType)
                                        }
                                    },
                                    onLongClick = {
                                        selectedPaths = if (isSelected) {
                                            selectedPaths - entry.virtualPath
                                        } else {
                                            selectedPaths + entry.virtualPath
                                        }
                                    }
                                ),
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) SkySoft else SurfaceDark,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) SkyAccent.copy(alpha = 0.45f) else BorderSubtleDark
                            ),
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (inSelectionMode) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (isSelected) SkyAccent else TextMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(iconColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = null,
                                        tint = iconColor,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subMeta = if (entry.isDirectory) {
                                        if (entry.lastModifiedMillis > 0L) {
                                            "Dossier · ${Formatters.formatDateTime(entry.lastModifiedMillis)}"
                                        } else {
                                            "Dossier"
                                        }
                                    } else {
                                        val datePart = if (entry.lastModifiedMillis > 0L) {
                                            " · ${Formatters.formatDateTime(entry.lastModifiedMillis)}"
                                        } else ""
                                        "${Formatters.formatBytes(entry.sizeBytes)}$datePart"
                                    }
                                    Text(
                                        text = subMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (!inSelectionMode) {
                                    if (entry.isDirectory) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = TextMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(2.dp))
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "Actions",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                            containerColor = SurfaceElevatedDark
                                        ) {
                                            if (!entry.isDirectory) {
                                                DropdownMenuItem(
                                                    text = { Text("Ouvrir", color = TextPrimary) },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.AutoMirrored.Filled.OpenInNew,
                                                            contentDescription = null,
                                                            tint = SkyAccent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onOpenFile(entry.uri, entry.mimeType)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Partager", color = TextPrimary) },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Default.Share,
                                                            contentDescription = null,
                                                            tint = EmeraldActive,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onShareFiles(listOf(entry.uri), entry.mimeType)
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Renommer", color = TextPrimary) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.DriveFileRenameOutline,
                                                        contentDescription = null,
                                                        tint = AmberWarn,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    renameTarget = entry
                                                    renameInput = entry.name
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Détails", color = TextPrimary) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Info,
                                                        contentDescription = null,
                                                        tint = TextSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    detailsTarget = entry
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Supprimer", color = CrimsonError) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = null,
                                                        tint = CrimsonError,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    deleteTarget = entry
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredEntries.size > visibleEntries.size) {
                        item(key = "files-show-more") {
                            OutlinedButton(
                                onClick = { displayLimit += 150 },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderDark),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SkyAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Text(
                                    text = "Afficher plus (${filteredEntries.size - visibleEntries.size} restants)",
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // 3B. Transferts : cartes indépendantes, lecture claire
            item(key = "transfers-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fichiers transférés",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Ouvrir, partager ou supprimer les fichiers reçus et envoyés",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            item(key = "transfers-filter") {
                ProSegmentedBar(
                    options = listOf(
                        TransferFilter.ALL to "Tous",
                        TransferFilter.RECEIVED to "Reçus",
                        TransferFilter.SENT to "Envoyés"
                    ),
                    selected = transferFilter,
                    onSelect = { transferFilter = it }
                )
            }

            if (filteredTransfers.isEmpty()) {
                item(key = "transfers-empty") {
                    ProCard {
                        ProEmptyState(
                            icon = Icons.Default.ArrowDownward,
                            title = "Aucun transfert enregistré",
                            subtitle = "Les fichiers reçus ou envoyés via SFTP, FTPS et FTP apparaîtront ici."
                        )
                    }
                }
            } else {
                item(key = "transfers-count") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${filteredTransfers.size} transfert${if (filteredTransfers.size > 1) "s" else ""}${if (filteredTransfers.size > 60) " · 60 affichés" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        if (state.transfers.isNotEmpty()) {
                            TextButton(onClick = onClearTransfers) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Vider l'historique",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                items(
                    items = filteredTransfers.take(60),
                    key = { it.id }
                ) { tr ->
                    val isReceived = tr.direction == TransferDirection.UPLOAD
                    val dirColor = if (isReceived) SkyAccent else EmeraldActive
                    val pathLabel = tr.virtualPath.ifBlank { "/${tr.fileName}" }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, BorderSubtleDark),
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(dirColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isReceived) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                        contentDescription = if (isReceived) "Reçu" else "Envoyé",
                                        tint = dirColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = tr.fileName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${tr.protocol.displayName} · ${Formatters.formatBytes(tr.bytesTransferred)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = FontFamily.Monospace,
                                        color = dirColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$pathLabel · ${Formatters.formatDateTime(tr.timestampMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenTransferFile(tr) },
                                    shape = RoundedCornerShape(11.dp),
                                    border = BorderStroke(1.dp, BorderDark),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = SurfaceRecessedDark
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        tint = SkyAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Ouvrir",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onShareTransferFile(tr) },
                                    shape = RoundedCornerShape(11.dp),
                                    border = BorderStroke(1.dp, BorderDark),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = SurfaceRecessedDark
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = null,
                                        tint = EmeraldActive,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Partager",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = { deleteTransferTarget = tr },
                                    shape = RoundedCornerShape(11.dp),
                                    border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.35f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = CrimsonSoft.copy(alpha = 0.55f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Supprimer le fichier",
                                        tint = CrimsonError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

    }

    // Dialogue : Nouveau dossier
    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Créer un dossier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Emplacement : ${state.safCurrentPath}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = SkyAccent
                    )
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("Nom du dossier") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = proTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateFolder(newFolderName)
                            showNewFolderDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = CanvasDark)
                ) {
                    Text("Créer", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    // Dialogue : Renommer
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text(if (target.isDirectory) "Renommer le dossier" else "Renommer le fichier") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Nouveau nom") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = proTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank() && renameInput.trim() != target.name) {
                            onRenameEntry(target.virtualPath, renameInput)
                        }
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = CanvasDark)
                ) {
                    Text("Renommer", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    // Dialogue : Confirmer suppression unitaire
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Confirmer la suppression") },
            text = {
                Text(
                    text = "Supprimer définitivement « ${target.name} » du stockage Android ? Cette action est irréversible."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEntry(target.virtualPath)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = CanvasDark)
                ) {
                    Text("Supprimer", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    // Dialogue : Confirmer suppression multiple
    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Supprimer ${selectedPaths.size} élément(s) ?") },
            text = {
                Text("Les fichiers et dossiers sélectionnés seront définitivement supprimés du stockage Android.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEntries(selectedPaths)
                        selectedPaths = emptySet()
                        showBatchDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = CanvasDark)
                ) {
                    Text("Supprimer tout", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    // Dialogue : Confirmer suppression d'un fichier depuis l'historique des transferts
    deleteTransferTarget?.let { tr ->
        AlertDialog(
            onDismissRequest = { deleteTransferTarget = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Supprimer le fichier ?") },
            text = {
                Text(
                    text = "Supprimer définitivement « ${tr.fileName} » du dossier partagé ?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransferFile(tr)
                        deleteTransferTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = CanvasDark)
                ) {
                    Text("Supprimer", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTransferTarget = null }) {
                    Text("Annuler", color = TextSecondary)
                }
            }
        )
    }

    // Dialogue : Détails d'un fichier/dossier
    detailsTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Propriétés") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailLine("Nom", target.name)
                    DetailLine("Chemin", target.virtualPath)
                    DetailLine("Type", if (target.isDirectory) "Dossier" else (target.mimeType ?: "Fichier"))
                    if (!target.isDirectory) {
                        DetailLine("Taille", "${Formatters.formatBytes(target.sizeBytes)} (${target.sizeBytes} o)")
                    }
                    if (target.lastModifiedMillis > 0L) {
                        DetailLine("Modifié", Formatters.formatDateTime(target.lastModifiedMillis))
                    }
                    DetailLine("Droits SAF", if (target.canWrite) "Lecture & écriture" else "Lecture seule")
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsTarget = null }) {
                    Text("Fermer", color = SkyAccent)
                }
            }
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary
        )
    }
}

private fun resolveFileIconAndColor(entry: SafEntryInfo): Pair<ImageVector, Color> {
    if (entry.isDirectory) return Icons.Default.Folder to SkyAccent
    val mime = entry.mimeType.orEmpty().lowercase()
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic") ->
            Icons.Default.Image to EmeraldActive
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "webm") ->
            Icons.Default.Movie to AmberWarn
        mime.startsWith("audio/") || ext in setOf("mp3", "wav", "flac", "ogg", "m4a", "aac") ->
            Icons.Default.AudioFile to SkyAccent
        mime == "application/pdf" || ext == "pdf" ->
            Icons.Default.PictureAsPdf to CrimsonError
        ext == "apk" ->
            Icons.Default.Android to EmeraldActive
        ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2") ->
            Icons.Default.FolderZip to AmberWarn
        ext in setOf("kt", "java", "js", "ts", "json", "xml", "yml", "yaml", "py", "sh", "html", "css", "md") ->
            Icons.Default.Code to SkyAccent
        else -> Icons.Default.Description to TextSecondary
    }
}
