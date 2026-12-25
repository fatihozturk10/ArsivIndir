package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

object StudioSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val smMd = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object StudioCorners {
    val chip = RoundedCornerShape(12.dp)
    val button = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(24.dp)
}

private val CinemaArchiveColorScheme = darkColorScheme(
    primary = StudioAccent,
    onPrimary = StudioOnAccent,
    primaryContainer = StudioAccentContainer,
    onPrimaryContainer = StudioOnAccentContainer,
    secondary = StudioTextPrimary,
    onSecondary = StudioBackground,
    secondaryContainer = StudioElevatedSurface,
    onSecondaryContainer = StudioTextPrimary,
    tertiary = StudioSuccess,
    onTertiary = StudioOnSuccess,
    tertiaryContainer = StudioSuccessContainer,
    onTertiaryContainer = StudioSuccess,
    background = StudioBackground,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioElevatedSurface,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioBackground,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioElevatedSurface,
    surfaceContainerHighest = StudioElevatedSurface,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = StudioError,
    onError = StudioOnError,
    errorContainer = StudioErrorContainer,
    onErrorContainer = StudioOnErrorContainer
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),   // Chips: 12dp
    medium = RoundedCornerShape(16.dp),  // Buttons & Controls: 16dp
    large = RoundedCornerShape(24.dp),   // Cards & Panels: 24dp
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ArsivIndirTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CinemaArchiveColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
