package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkStudioColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF041C2B),
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = CoralPulse,
    onSecondary = Color(0xFF2B0712),
    secondaryContainer = CoralContainer,
    onSecondaryContainer = Color(0xFFFFD5DC),
    tertiary = AmberGold,
    onTertiary = Color(0xFF2B1C00),
    background = StudioObsidian,
    onBackground = InkWhite,
    surface = StudioSlate,
    onSurface = InkWhite,
    surfaceVariant = StudioPanel,
    onSurfaceVariant = InkMuted,
    surfaceContainer = StudioPanel,
    surfaceContainerHigh = StudioElevated,
    outline = StudioBorder,
    outlineVariant = Color(0xFF252A3C)
)

private val LightStudioColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0ECFF),
    onPrimaryContainer = Color(0xFF00263D),
    secondary = RoseSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E0),
    onSecondaryContainer = Color(0xFF400014),
    tertiary = Color(0xFFD97706),
    background = PaperBackground,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperElevated,
    onSurfaceVariant = PaperMuted,
    outline = Color(0xFFD1D7E6)
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TrazoLibreTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkStudioColorScheme else LightStudioColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
