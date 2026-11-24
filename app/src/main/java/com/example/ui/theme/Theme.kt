package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AriaDarkColorScheme = darkColorScheme(
    primary = AlphaCyan,
    onPrimary = ObsidianCanvas,
    primaryContainer = AlphaCyanContainer,
    onPrimaryContainer = CrispIce,
    secondary = BetaAmber,
    onSecondary = ObsidianCanvas,
    secondaryContainer = BetaAmberContainer,
    onSecondaryContainer = CrispIce,
    tertiary = ArbiterEmerald,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = ArbiterEmeraldContainer,
    onTertiaryContainer = CrispIce,
    error = ConscienceCoral,
    onError = ObsidianCanvas,
    errorContainer = ConscienceCoralContainer,
    onErrorContainer = CrispIce,
    background = ObsidianCanvas,
    onBackground = CrispIce,
    surface = DeepSlateSurface,
    onSurface = CrispIce,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = CoolSilver,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = DeepSlateSurface,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = HighestSlate,
    surfaceContainerHighest = HighestSlate,
    outline = GlassBorder,
    outlineVariant = MutedSlate
)

private val AriaLightColorScheme = lightColorScheme(
    primary = AlphaBlueDark,
    onPrimary = DaylightSurface,
    primaryContainer = AlphaCyan.copy(alpha = 0.16f),
    onPrimaryContainer = DaylightInk,
    secondary = BetaAmberDark,
    onSecondary = DaylightSurface,
    secondaryContainer = BetaAmber.copy(alpha = 0.18f),
    onSecondaryContainer = DaylightInk,
    tertiary = ArbiterGreenDark,
    onTertiary = DaylightSurface,
    tertiaryContainer = ArbiterEmerald.copy(alpha = 0.18f),
    onTertiaryContainer = DaylightInk,
    error = ConscienceRedDark,
    onError = DaylightSurface,
    background = DaylightPaper,
    onBackground = DaylightInk,
    surface = DaylightSurface,
    onSurface = DaylightInk,
    surfaceVariant = DaylightElevated,
    onSurfaceVariant = DaylightMuted,
    outline = DaylightMuted.copy(alpha = 0.35f)
)

val AriaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AriaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AriaDarkColorScheme else AriaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AriaTypography,
        shapes = AriaShapes,
        content = content
    )
}
