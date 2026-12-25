package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CadenceLightColors = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = TerracottaOnPrimary,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = TerracottaOnContainer,
    secondary = BronzeSecondary,
    onSecondary = ParchmentSurface,
    secondaryContainer = BronzeContainer,
    onSecondaryContainer = EspressoInk,
    tertiary = SageTertiary,
    onTertiary = ParchmentSurface,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = EspressoInk,
    background = ParchmentBackground,
    onBackground = EspressoInk,
    surface = ParchmentSurface,
    onSurface = EspressoInk,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = UmberInk,
    surfaceContainerLowest = ParchmentSurface,
    surfaceContainerLow = ParchmentBackground,
    surfaceContainer = ParchmentSurfaceVariant,
    surfaceContainerHigh = ParchmentOutlineVariant,
    surfaceContainerHighest = ParchmentOutline,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant,
    error = ErrorRust,
    onError = ParchmentSurface,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorRust,
)

private val CadenceDarkColors = darkColorScheme(
    primary = WarmGoldPrimary,
    onPrimary = WarmGoldOnPrimary,
    primaryContainer = WarmGoldContainer,
    onPrimaryContainer = WarmGoldOnContainer,
    secondary = DustyRoseSecondary,
    onSecondary = MidnightBackground,
    secondaryContainer = DustyRoseContainer,
    onSecondaryContainer = VellumInk,
    tertiary = EucalyptusTertiary,
    onTertiary = MidnightBackground,
    tertiaryContainer = EucalyptusContainer,
    onTertiaryContainer = VellumInk,
    background = MidnightBackground,
    onBackground = VellumInk,
    surface = ObsidianSurface,
    onSurface = VellumInk,
    surfaceVariant = WalnutSurfaceVariant,
    onSurfaceVariant = MutedVellum,
    surfaceContainerLowest = MidnightBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = WalnutSurfaceVariant,
    surfaceContainerHigh = WalnutElevated,
    surfaceContainerHighest = DarkOutline,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorCoral,
    onError = MidnightBackground,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorCoral,
)

val CadenceShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CadenceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) CadenceDarkColors else CadenceLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = CadenceShapes,
        content = content,
    )
}
