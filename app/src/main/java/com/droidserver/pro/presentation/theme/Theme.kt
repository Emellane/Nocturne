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

// Palette « obsidienne » : noirs profonds, gris froids et accents néon maîtrisés.
val CanvasDark = Color(0xFF050608)
val SurfaceDark = Color(0xFF0C0E13)
val SurfaceRecessedDark = Color(0xFF080A0E)
val SurfaceElevatedDark = Color(0xFF141821)
val BorderDark = Color(0xFF202631)
val BorderSubtleDark = Color(0xFF151A22)

val SkyAccent = Color(0xFF4CC9F0)
val SkySoft = Color(0xFF0A2430)
val EmeraldActive = Color(0xFF34D399)
val EmeraldSoft = Color(0xFF0A2620)
val AmberWarn = Color(0xFFF5B544)
val AmberSoft = Color(0xFF2A1F0C)
val CrimsonError = Color(0xFFF87171)
val CrimsonSoft = Color(0xFF2B1317)

val TextPrimary = Color(0xFFF4F6F9)
val TextSecondary = Color(0xFFA1ACBA)
val TextMuted = Color(0xFF5F6B7A)

private val NocturneDarkColorScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = Color(0xFF031820),
    primaryContainer = SkySoft,
    onPrimaryContainer = SkyAccent,
    secondary = EmeraldActive,
    onSecondary = Color(0xFF032015),
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = EmeraldActive,
    tertiary = AmberWarn,
    onTertiary = Color(0xFF2B1B00),
    background = CanvasDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevatedDark,
    onSurfaceVariant = TextSecondary,
    outline = BorderDark,
    outlineVariant = BorderSubtleDark,
    error = CrimsonError,
    onError = Color.White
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
