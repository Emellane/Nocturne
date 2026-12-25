// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.BorderSubtleDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.SkyAccent
import com.droidserver.pro.presentation.theme.SurfaceDark
import com.droidserver.pro.presentation.theme.SurfaceElevatedDark
import com.droidserver.pro.presentation.theme.SurfaceRecessedDark
import com.droidserver.pro.presentation.theme.TextMuted
import com.droidserver.pro.presentation.theme.TextPrimary
import com.droidserver.pro.presentation.theme.TextSecondary

/** Carte de base : coins généreux, contour discret, aucune élévation (style plat premium). */
@Composable
fun ProCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceDark,
    borderColor: Color = BorderDark,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
fun ProSectionHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = SkyAccent,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconTint.copy(alpha = 0.11f))
                        .border(1.dp, iconTint.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun ProDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = BorderSubtleDark
    )
}

@Composable
fun <T> ProSegmentedBar(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceRecessedDark)
            .border(1.dp, BorderSubtleDark, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) SurfaceElevatedDark else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, SkyAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        } else {
                            Modifier
                        }
                    )
                    .clickable(enabled = enabled) { onSelect(value) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        !enabled -> TextMuted
                        isSelected -> SkyAccent
                        else -> TextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ProEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceRecessedDark)
                .border(1.dp, BorderDark, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Tuile de réglage réutilisable : titre + description à gauche, interrupteur à droite.
 * Reprend le langage visuel des cartes de liste (surface encastrée, coins 16 dp).
 */
@Composable
fun ProToggleTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = SkyAccent,
    subtitleMaxLines: Int = 2
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceRecessedDark,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) accent.copy(alpha = 0.30f) else BorderSubtleDark
        ),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) TextPrimary else TextSecondary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (checked) accent.copy(alpha = 0.85f) else TextSecondary,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = checked,
                enabled = enabled,
                colors = proSwitchColors(accent),
                onCheckedChange = onCheckedChange
            )
        }
    }
}

/** Couleurs communes des boutons secondaires (contour discret, surface encastrée lisible). */
@Composable
fun proOutlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
    containerColor = SurfaceRecessedDark,
    contentColor = TextPrimary,
    disabledContainerColor = SurfaceRecessedDark.copy(alpha = 0.55f),
    disabledContentColor = TextMuted
)

@Composable
fun proTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SkyAccent,
    unfocusedBorderColor = BorderDark,
    disabledBorderColor = BorderSubtleDark,
    focusedContainerColor = SurfaceRecessedDark,
    unfocusedContainerColor = SurfaceRecessedDark,
    disabledContainerColor = SurfaceRecessedDark.copy(alpha = 0.55f),
    focusedLabelColor = SkyAccent,
    unfocusedLabelColor = TextSecondary,
    cursorColor = SkyAccent,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    disabledTextColor = TextMuted
)

@Composable
fun proSwitchColors(activeColor: Color = SkyAccent): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = CanvasDark,
    checkedTrackColor = activeColor,
    checkedBorderColor = activeColor,
    uncheckedThumbColor = TextSecondary,
    uncheckedTrackColor = SurfaceElevatedDark,
    uncheckedBorderColor = BorderDark,
    disabledCheckedThumbColor = CanvasDark.copy(alpha = 0.7f),
    disabledCheckedTrackColor = activeColor.copy(alpha = 0.35f),
    disabledUncheckedThumbColor = TextMuted,
    disabledUncheckedTrackColor = SurfaceElevatedDark.copy(alpha = 0.5f)
)

/**
 * Marque pixelisée Nocturne : deux flèches de transfert (montée menthe pastel / descente bleu pastel)
 * composées de 136 petits cubes 3D sur une grille 20×20, identiques à l'icône de l'application.
 * Chaque cube possède une tranche sombre, une face colorée et un reflet clair en haut à gauche.
 */
@Composable
fun PixelLogo(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    val upCells = remember {
        buildList {
            // Tête de la flèche montante (colonnes 1..8, rangées 1..4)
            for (dr in 0..3) {
                for (dc in 0..7) {
                    if (dc in (3 - dr)..(4 + dr)) add((1 + dc) to (1 + dr))
                }
            }
            // Hampe (colonnes 3..6, rangées 5..16)
            for (r in 5..16) {
                for (dc in 2..5) add((1 + dc) to r)
            }
        }
    }
    val downCells = remember {
        buildList {
            // Hampe (colonnes 13..16, rangées 3..14)
            for (r in 3..14) {
                for (dc in 2..5) add((11 + dc) to r)
            }
            // Tête de la flèche descendante (colonnes 11..18, rangées 15..18)
            for (dr in 0..3) {
                for (dc in 0..7) {
                    if (dc in dr..(7 - dr)) add((11 + dc) to (15 + dr))
                }
            }
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(CanvasDark)
            .border(1.dp, BorderDark, RoundedCornerShape(9.dp))
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = this.size.minDimension / 20f
            val cube = cell * (2.2f / 2.8f)
            val face = cube * 0.84f
            val glint = cube * 0.26f

            fun drawCubeArrow(
                cells: List<Pair<Int, Int>>,
                shadow: Color,
                main: Color,
                bright: Color,
                deep: Color,
                highlight: Color
            ) {
                // Tranche sombre (bas / droite) de chaque cube
                cells.forEach { (col, row) ->
                    drawRect(
                        color = shadow,
                        topLeft = Offset(col * cell, row * cell),
                        size = Size(cube, cube)
                    )
                }
                // Face colorée avec variation de teinte déterministe (mosaïque)
                cells.forEach { (col, row) ->
                    val body = when ((col * 7 + row * 13) % 5) {
                        0 -> bright
                        1 -> deep
                        else -> main
                    }
                    drawRect(
                        color = body,
                        topLeft = Offset(col * cell, row * cell),
                        size = Size(face, face)
                    )
                }
                // Reflet clair en haut à gauche
                cells.forEach { (col, row) ->
                    drawRect(
                        color = highlight,
                        topLeft = Offset(col * cell, row * cell),
                        size = Size(glint, glint),
                        alpha = 0.88f
                    )
                }
            }

            drawCubeArrow(
                cells = upCells,
                shadow = Color(0xFF5F8A7B),
                main = Color(0xFFB7E0CC),
                bright = Color(0xFFD6F0E3),
                deep = Color(0xFF8FBFAC),
                highlight = Color(0xFFF0FBF5)
            )
            drawCubeArrow(
                cells = downCells,
                shadow = Color(0xFF5A7391),
                main = Color(0xFFB4CDEB),
                bright = Color(0xFFD3E3F7),
                deep = Color(0xFF8AA9CC),
                highlight = Color(0xFFEEF5FE)
            )
        }
    }
}

@Composable
fun QrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp
) {
    val matrix = remember(content) {
        runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }

    val density = LocalDensity.current
    val canvasSizePx = with(density) { (size - 28.dp).toPx() }
    // Un seul Path mis en cache par matrice/taille : un redraw coûte 1 drawPath
    // au lieu de plusieurs centaines de drawRect.
    val darkPath = remember(matrix, canvasSizePx) {
        matrix?.let { m ->
            val cols = m.width
            val rows = m.height
            if (cols > 0 && rows > 0) {
                val cellW = canvasSizePx / cols
                val cellH = canvasSizePx / rows
                Path().apply {
                    for (y in 0 until rows) {
                        for (x in 0 until cols) {
                            if (m.get(x, y)) {
                                addRect(
                                    Rect(
                                        left = x * cellW,
                                        top = y * cellH,
                                        right = (x + 1) * cellW + 0.5f,
                                        bottom = (y + 1) * cellH + 0.5f
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                null
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (darkPath != null) {
            Canvas(modifier = Modifier.size(size - 28.dp)) {
                drawPath(darkPath, color = Color(0xFF050608))
            }
        }
    }
}
