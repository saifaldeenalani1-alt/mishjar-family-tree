package com.mishjar.familytree.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MishjarColorScheme = lightColorScheme(
    primary = DeepGreen,
    onPrimary = Color.White,
    primaryContainer = DeepGreenSoft,
    onPrimaryContainer = DeepGreenDark,
    secondary = Gold,
    onSecondary = Color.White,
    secondaryContainer = GoldSoft,
    onSecondaryContainer = Color(0xFF4A3717),
    tertiary = FemaleRose,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5DDE1),
    onTertiaryContainer = Color(0xFF4C1924),
    background = Cream,
    onBackground = Ink,
    surface = CardCream,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF0E7D7),
    onSurfaceVariant = InkMuted,
    surfaceTint = DeepGreen,
    outline = Color(0xFFC9B99F),
    outlineVariant = Divider,
    error = Danger,
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color(0xFF1A1712),
)

private val MishjarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MishjarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MishjarColorScheme,
        typography = MishjarTypography,
        shapes = MishjarShapes,
        content = content,
    )
}
