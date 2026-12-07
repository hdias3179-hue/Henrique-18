package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ViralCutDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = DeepCobalt,
    onPrimaryContainer = TextPrimary,
    secondary = NeonCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = ElevatedSlate,
    onSecondaryContainer = NeonCyan,
    tertiary = CyberViolet,
    onTertiary = TextPrimary,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = CardGlass,
    surfaceContainerHighest = SurfaceHighlight,
    outline = BorderSubtle,
    outlineVariant = BorderActive,
    error = CoralError,
    onError = TextPrimary
)

val ViralCutShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ViralCutTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ViralCutDarkColorScheme,
        typography = ViralCutTypography,
        shapes = ViralCutShapes,
        content = content
    )
}
