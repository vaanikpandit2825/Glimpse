package com.example.glimpse.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic colour roles for GLIMPSE. Screens should read colours from [GlimpseTheme.colors]
 * (never hardcode hex values or Color.White) so light and dark mode both stay correct.
 *
 * Contrast (WCAG): primary text >= 16:1, secondary text >= 5.8:1 light / 7:1 dark, accent and
 * safety text/buttons >= 4.8:1. [textDisabled] is for disabled content only.
 */
@Immutable
class GlimpseColors(
    val isDark: Boolean,
    /** App background behind everything. */
    val canvas: Color,
    /** Cards, sheets, list groups. */
    val surface: Color,
    /** Inputs, chips, pressed rows. */
    val surfaceSunken: Color,
    /** Dialogs and menus floating above [surface]. */
    val surfaceOverlay: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val safety: Color,
    val onSafety: Color,
    val safetySoft: Color,
    val onSafetySoft: Color,
    /** Location freshness / presence. Use for dots and badges, not for body text. */
    val live: Color,
    val recent: Color,
    val offline: Color,
    val warningSoft: Color,
    val onWarningSoft: Color,
    val scrim: Color,
)

val LightGlimpseColors = GlimpseColors(
    isDark = false,
    canvas = Color(0xFFF7F5F0),
    surface = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFEFECE5),
    surfaceOverlay = Color(0xFFFFFFFF),
    hairline = Color(0xFFE6E2D8),
    hairlineStrong = Color(0xFFC9C4B8),
    textPrimary = Color(0xFF14181F),
    textSecondary = Color(0xFF625F58),
    textDisabled = Color(0xFF8F8C82),
    accent = Color(0xFF0B6E77),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFD9F0F2),
    onAccentSoft = Color(0xFF0B6E77),
    safety = Color(0xFFC8323A),
    onSafety = Color(0xFFFFFFFF),
    safetySoft = Color(0xFFFFE4E4),
    onSafetySoft = Color(0xFF9E1F26),
    live = Color(0xFF1E8F5A),
    recent = Color(0xFFB77900),
    offline = Color(0xFF8F8C82),
    warningSoft = Color(0xFFFFF0CC),
    onWarningSoft = Color(0xFF6B4500),
    scrim = Color(0x66000000),
)

val DarkGlimpseColors = GlimpseColors(
    isDark = true,
    canvas = Color(0xFF111113),
    surface = Color(0xFF1C1C1F),
    surfaceSunken = Color(0xFF26262A),
    surfaceOverlay = Color(0xFF262629),
    hairline = Color(0xFF2E2E33),
    hairlineStrong = Color(0xFF45454C),
    textPrimary = Color(0xFFF0EDE6),
    textSecondary = Color(0xFFA19F96),
    textDisabled = Color(0xFF6A6962),
    accent = Color(0xFF4CC3CD),
    onAccent = Color(0xFF06262A),
    accentSoft = Color(0xFF0D3438),
    onAccentSoft = Color(0xFF7FD6DE),
    safety = Color(0xFFFF6B70),
    onSafety = Color(0xFF2A0507),
    safetySoft = Color(0xFF3A1112),
    onSafetySoft = Color(0xFFFFB3B6),
    live = Color(0xFF3DD68C),
    recent = Color(0xFFF5B544),
    offline = Color(0xFF71717A),
    warningSoft = Color(0xFF3A2A06),
    onWarningSoft = Color(0xFFF5D08A),
    scrim = Color(0x99000000),
)

val LocalGlimpseColors = staticCompositionLocalOf { LightGlimpseColors }

