package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SaathiDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidOnPrimary,
    primaryContainer = DeepTealContainer,
    onPrimaryContainer = OnDeepTeal,
    secondary = WarmAmber,
    onSecondary = VoidOnPrimary,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = EmeraldSuccess,
    onTertiary = VoidOnPrimary,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldSuccess,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = SlateCard,
    surfaceContainerHigh = SlateCardElevated,
    surfaceContainerHighest = SlateCardHigh,
    outline = HairlineBorderStrong,
    outlineVariant = HairlineBorder,
    error = CoralError,
    onError = VoidOnPrimary,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError
)

val SaathiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SaathiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SaathiDarkColorScheme,
        typography = AppTypography,
        shapes = SaathiShapes,
        content = content
    )
}
