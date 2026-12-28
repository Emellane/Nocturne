// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.droidserver.pro.R
import com.droidserver.pro.domain.model.ServerLifecycleStatus
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.usecase.StartValidationResult
import com.droidserver.pro.domain.usecase.ToggleServerUseCase
import com.droidserver.pro.presentation.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Tuile Paramètres Rapides Android (Quick Settings) permettant de démarrer ou d'arrêter
 * Nocturne directement depuis le volet de raccourcis système.
 */
@AndroidEntryPoint
class DroidServerQuickTileService : TileService() {

    @Inject lateinit var telemetryRepository: ServerTelemetryRepository
    @Inject lateinit var toggleServerUseCase: ToggleServerUseCase

    override fun onStartListening() {
        super.onStartListening()
        refreshTileVisual()
    }

    override fun onClick() {
        super.onClick()
        val currentStatus = telemetryRepository.runtimeState.value.status
        val isRunningOrStarting = currentStatus == ServerLifecycleStatus.RUNNING ||
            currentStatus == ServerLifecycleStatus.STARTING

        if (currentStatus == ServerLifecycleStatus.STOPPING) {
            // Arrêt déjà en cours : réémettre stop (idempotent) sans jamais redémarrer.
            toggleServerUseCase.stop()
        } else if (isRunningOrStarting) {
            toggleServerUseCase.stop()
        } else {
            when (toggleServerUseCase.start()) {
                is StartValidationResult.Ready -> Unit
                is StartValidationResult.Blocked -> {
                    // Ouvre l'application si le dossier partagé ou les identifiants manquent encore
                    val launchIntent = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    val pending = PendingIntent.getActivity(
                        this,
                        101,
                        launchIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    startActivityAndCollapse(pending)
                }
            }
        }
        refreshTileVisual()
    }

    private fun refreshTileVisual() {
        val tile = qsTile ?: return
        val runtime = telemetryRepository.runtimeState.value
        when (runtime.status) {
            ServerLifecycleStatus.RUNNING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.quick_tile_label)
                tile.subtitle = runtime.localIpAddress
            }
            ServerLifecycleStatus.STARTING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.quick_tile_label)
                tile.subtitle = "Démarrage..."
            }
            ServerLifecycleStatus.STOPPING -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.quick_tile_label)
                tile.subtitle = "Arrêt..."
            }
            ServerLifecycleStatus.ERROR -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.quick_tile_label)
                tile.subtitle = "Erreur"
            }
            ServerLifecycleStatus.STOPPED -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.quick_tile_label)
                tile.subtitle = "Arrêté"
            }
        }
        tile.updateTile()
    }
}
