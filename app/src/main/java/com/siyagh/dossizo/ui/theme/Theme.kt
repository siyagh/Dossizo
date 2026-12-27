package com.siyagh.dossizo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF1F2A44)
private val StampGreen = Color(0xFF0E7C5A)
private val Paper = Color(0xFFF7F8FA)
private val Alert = Color(0xFFC2410C)

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E6F0),
    onPrimaryContainer = Ink,
    secondary = StampGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEFE8),
    onSecondaryContainer = Color(0xFF07503A),
    tertiary = StampGreen,
    onTertiary = Color.White,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9ECF2),
    onSurfaceVariant = Color(0xFF505B72),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE9ECF2),
    outline = Color(0xFF76819A),
    outlineVariant = Color(0xFFD3D9E4),
    error = Alert,
    onError = Color.White,
    errorContainer = Color(0xFFFCE9DF),
    onErrorContainer = Color(0xFF7A2A08),
    inverseSurface = Ink,
    inverseOnSurface = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC6D2EE),
    onPrimary = Ink,
    primaryContainer = Color(0xFF2E3B59),
    onPrimaryContainer = Color(0xFFE1E8F8),
    secondary = Color(0xFF63CFA8),
    onSecondary = Color(0xFF06291E),
    secondaryContainer = Color(0xFF10402F),
    onSecondaryContainer = Color(0xFFBDEBD9),
    tertiary = Color(0xFF63CFA8),
    onTertiary = Color(0xFF06291E),
    background = Color(0xFF10151F),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF10151F),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF29324A),
    onSurfaceVariant = Color(0xFFB0BACD),
    surfaceContainerLowest = Color(0xFF181F2D),
    surfaceContainerLow = Color(0xFF181F2D),
    surfaceContainer = Color(0xFF181F2D),
    surfaceContainerHigh = Color(0xFF1D2536),
    surfaceContainerHighest = Color(0xFF29324A),
    outline = Color(0xFF8590A8),
    outlineVariant = Color(0xFF343E55),
    error = Color(0xFFFF9D6E),
    onError = Color(0xFF3F1402),
    errorContainer = Color(0xFF4A2110),
    onErrorContainer = Color(0xFFFFD9C6),
    inverseSurface = Color(0xFFE6EAF2),
    inverseOnSurface = Ink,
)

private val DossizoTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Chiffres de largeur fixe : les poids se comparent d'un coup d'œil. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")

@Composable
fun DossizoTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = DossizoTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(8.dp),
            large = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}
