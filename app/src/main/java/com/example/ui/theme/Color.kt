package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

// Cinematic Film Archive & Soundwave Palette
val StudioBackground = Color(0xFF0B0E14)
val StudioSurface = Color(0xFF151A23)
val StudioElevatedSurface = Color(0xFF222936)
val StudioGlassSurface = Color(0xFF151A23)
val StudioDockSurface = Color(0xF5151A23)

val StudioBorder = Color(0xFF262E3C)
val StudioBorderSubtle = Color(0xFF1D2430)
val StudioSpecularRim = Color(0x24F4EFE6)

val StudioTextPrimary = Color(0xFFF4EFE6)
val StudioTextSecondary = Color(0xFF9AA3B2)
val StudioTextMuted = Color(0xFF9AA3B2)

// Signature Warm Amber -> Sunset Coral accent (ONLY primary actions & real progress)
val StudioAccent = Color(0xFFFFC56E)
val StudioAccentEnd = Color(0xFFFF7A52)
val StudioOnAccent = Color(0xFF0B0E14)
val StudioAccentContainer = Color(0xFF2A231B)
val StudioOnAccentContainer = Color(0xFFFFC56E)

// Warm tonal highlight alias (keeps telemetry cohesive without neon clutter)
val StudioCyan = Color(0xFFFFC56E)
val StudioCyanEnd = Color(0xFFFF7A52)
val StudioCyanContainer = Color(0xFF222936)

// Subtle cinema ambient depth
val StudioViolet = Color(0xFF222936)

// Semantic status colors
val StudioError = Color(0xFFFF6B6B)
val StudioOnError = Color(0xFF0B0E14)
val StudioErrorContainer = Color(0xFF2D191D)
val StudioOnErrorContainer = Color(0xFFFFB5B5)

val StudioSuccess = Color(0xFF5ED69A)
val StudioSuccessEnd = Color(0xFF47BE84)
val StudioOnSuccess = Color(0xFF0B0E14)
val StudioSuccessContainer = Color(0xFF142A22)

object StudioBrushes {
    val primaryCta = Brush.horizontalGradient(
        colors = listOf(StudioAccent, StudioAccentEnd)
    )

    val primaryCtaHorizontal = Brush.horizontalGradient(
        colors = listOf(StudioAccent, StudioAccentEnd)
    )

    val successCta = Brush.horizontalGradient(
        colors = listOf(StudioSuccess, StudioSuccessEnd)
    )

    val cyanAccent = Brush.horizontalGradient(
        colors = listOf(StudioAccent, StudioAccentEnd)
    )

    val progressBar = Brush.horizontalGradient(
        colors = listOf(StudioAccent, StudioAccentEnd)
    )

    val glassBorder: Brush = SolidColor(StudioBorder)

    val activeBorder = Brush.horizontalGradient(
        colors = listOf(StudioAccent, StudioAccentEnd)
    )

    val focusBorder: Brush = SolidColor(StudioAccent)

    val dockBorder: Brush = SolidColor(StudioBorder)

    val cardTopHighlight = Brush.verticalGradient(
        colors = listOf(
            Color(0x0AF4EFE6),
            Color.Transparent
        )
    )
}
