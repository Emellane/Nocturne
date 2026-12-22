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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.droidserver.pro.presentation.theme.BorderDark
import com.droidserver.pro.presentation.theme.BorderSubtleDark
import com.droidserver.pro.presentation.theme.CanvasDark
import com.droidserver.pro.presentation.theme.EmeraldActive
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
            color = TextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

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
 * Marque pixelisée Nocturne : deux flèches de transfert (montée émeraude / descente cyan)
 * dessinées sur une grille 16×16, identique à l'icône de l'application.
 */
@Composable
fun PixelLogo(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    val emeraldCells = remember {
        buildList {
            add(4 to 1); add(3 to 2); add(5 to 2); add(2 to 3); add(6 to 3); add(1 to 4); add(7 to 4)
            for (y in 5..13) { add(3 to y); add(4 to y); add(5 to y) }
        }
    }
    val cyanCells = remember {
        buildList {
            for (y in 2..10) { add(11 to y); add(12 to y); add(13 to y) }
            add(9 to 11); add(10 to 11); add(11 to 11); add(12 to 11); add(13 to 11); add(14 to 11); add(15 to 11)
            add(10 to 12); add(11 to 12); add(12 to 12); add(13 to 12); add(14 to 12)
            add(11 to 13); add(12 to 13); add(13 to 13)
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF050607))
            .border(1.dp, BorderDark, RoundedCornerShape(9.dp))
            .padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size - 10.dp)) {
            val cell = this.size.width / 16f
            emeraldCells.forEach { (x, y) ->
                drawRect(
                    color = EmeraldActive,
                    topLeft = Offset(x * cell, y * cell),
                    size = Size(cell + 0.3f, cell + 0.3f)
                )
            }
            cyanCells.forEach { (x, y) ->
                drawRect(
                    color = SkyAccent,
                    topLeft = Offset(x * cell, y * cell),
                    size = Size(cell + 0.3f, cell + 0.3f)
                )
            }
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

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (matrix != null) {
            Canvas(modifier = Modifier.size(size - 28.dp)) {
                val cols = matrix.width
                val rows = matrix.height
                if (cols > 0 && rows > 0) {
                    val cellW = this.size.width / cols
                    val cellH = this.size.height / rows
                    for (y in 0 until rows) {
                        for (x in 0 until cols) {
                            if (matrix.get(x, y)) {
                                drawRect(
                                    color = Color(0xFF050608),
                                    topLeft = Offset(x * cellW, y * cellH),
                                    size = Size(cellW + 0.5f, cellH + 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
