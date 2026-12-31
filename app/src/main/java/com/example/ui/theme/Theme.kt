package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = SaffronPrimary,
    onPrimary = OnSaffron,
    primaryContainer = SaffronDeep,
    onPrimaryContainer = SaffronBright,
    secondary = TealAccent,
    onSecondary = OnTeal,
    secondaryContainer = TealDeep,
    onSecondaryContainer = TealAccent,
    tertiary = SaffronBright,
    onTertiary = OnSaffron,
    background = ObsidianCanvas,
    onBackground = IvoryText,
    surface = CharcoalSurface,
    onSurface = IvoryText,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = ElevatedSlate,
    surfaceContainerHighest = ElevatedSlate,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioCoral,
    onError = IvoryText,
    errorContainer = StudioCoralContainer,
    onErrorContainer = StudioCoral
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LiveHindiDubbingTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
