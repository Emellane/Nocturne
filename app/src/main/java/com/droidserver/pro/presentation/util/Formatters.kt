// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)
    private val dateTimeFormat = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE)

    fun formatTime(millis: Long): String = timeFormat.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes o"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.FRANCE, "%.1f Ko", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.FRANCE, "%.2f Mo", mb)
        val gb = mb / 1024.0
        return String.format(Locale.FRANCE, "%.2f Go", gb)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        return "${formatBytes(bytesPerSec)}/s"
    }
}
