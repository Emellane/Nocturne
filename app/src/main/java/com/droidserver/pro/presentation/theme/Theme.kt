// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Palette « ardoise douce » : gris anthracite lisibles et accents pastel non agressifs.
val CanvasDark = Color(0xFF16171B)
val SurfaceDark = Color(0xFF1E2026)
val SurfaceRecessedDark = Color(0xFF111216)
val SurfaceElevatedDark = Color(0xFF272A32)
val BorderDark = Color(0xFF3A3F4A)
val BorderSubtleDark = Color(0xFF2B2F38)

// Accents pastel : bleu pervenche (principal), menthe (actif), pêche (alerte), rose poudré (erreur).
val SkyAccent = Color(0xFFAFC8F2)
val SkySoft = Color(0xFF2A3242)
val EmeraldActive = Color(0xFFB3DECB)
val EmeraldSoft = Color(0xFF243631)
val AmberWarn = Color(0xFFE9C9A6)
val AmberSoft = Color(0xFF3A3025)
val CrimsonError = Color(0xFFEBAEB4)
val CrimsonSoft = Color(0xFF3C2A2D)

val TextPrimary = Color(0xFFF1F2F5)
val TextSecondary = Color(0xFFB6BBC6)
val TextMuted = Color(0xFF8A909C)

private val NocturneDarkColorScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = CanvasDark,
    primaryContainer = SkySoft,
    onPrimaryContainer = TextPrimary,
    secondary = EmeraldActive,
    onSecondary = CanvasDark,
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = EmeraldActive,
    tertiary = AmberWarn,
    onTertiary = CanvasDark,
    background = CanvasDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevatedDark,
    onSurfaceVariant = TextSecondary,
    outline = BorderDark,
    outlineVariant = BorderSubtleDark,
    error = CrimsonError,
    onError = CanvasDark
)

private val NocturneTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun DroidServerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NocturneDarkColorScheme,
        typography = NocturneTypography,
        content = content
    )
}
