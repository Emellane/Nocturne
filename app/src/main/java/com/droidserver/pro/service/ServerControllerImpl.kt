// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.droidserver.pro.domain.model.ServerRuntimeState
import com.droidserver.pro.domain.repository.ServerController
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServerControllerImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    telemetryRepository: ServerTelemetryRepository
) : ServerController {

    override val runtimeState: StateFlow<ServerRuntimeState> = telemetryRepository.runtimeState

    override fun startServers() {
        val intent = Intent(context, FileServerForegroundService::class.java).apply {
            action = FileServerForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    override fun stopServers() {
        val intent = Intent(context, FileServerForegroundService::class.java).apply {
            action = FileServerForegroundService.ACTION_STOP
        }
        context.startService(intent)
    }
}
