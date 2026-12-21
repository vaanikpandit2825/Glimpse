package com.example.glimpse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

private fun GlimpseColors.toMaterial(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentSoft,
        onPrimaryContainer = onAccentSoft,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = surfaceSunken,
        onSecondaryContainer = textPrimary,
        tertiary = safety,
        onTertiary = onSafety,
        tertiaryContainer = safetySoft,
        onTertiaryContainer = onSafetySoft,
        error = safety,
        onError = onSafety,
        errorContainer = safetySoft,
        onErrorContainer = onSafetySoft,
        background = canvas,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceSunken,
        onSurfaceVariant = textSecondary,
        surfaceTint = Color.Transparent,
        outline = hairlineStrong,
        outlineVariant = hairline,
        scrim = Color.Black,
        inverseSurface = textPrimary,
        inverseOnSurface = canvas,
        inversePrimary = accent,
        surfaceBright = surface,
        surfaceDim = canvas,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceOverlay,
        surfaceContainerHighest = surfaceOverlay,
    )
}

/** Entry point for the app theme, plus [GlimpseTheme.colors] for the semantic palette. */
@Composable
fun GlimpseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false, // always off: consistent brand
    content: @Composable () -> Unit
) {
    val glimpseColors = if (darkTheme) DarkGlimpseColors else LightGlimpseColors
    val scheme = remember(glimpseColors) { glimpseColors.toMaterial() }
    CompositionLocalProvider(LocalGlimpseColors provides glimpseColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}

object GlimpseTheme {
    val colors: GlimpseColors
        @Composable
        @ReadOnlyComposable
        get() = LocalGlimpseColors.current
}
