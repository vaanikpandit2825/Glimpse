package com.example.glimpse.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp
)

/** Type scale. Sizes are sp so they follow the user's font-size setting; layouts must wrap. */
val Typography = Typography(
    displayLarge = style(40, 46, FontWeight.Bold, -0.8),
    displayMedium = style(34, 40, FontWeight.Bold, -0.6),
    displaySmall = style(30, 36, FontWeight.SemiBold, -0.7),
    headlineLarge = style(28, 34, FontWeight.SemiBold, -0.3),
    headlineMedium = style(22, 28, FontWeight.SemiBold, -0.2),
    headlineSmall = style(20, 26, FontWeight.SemiBold, -0.1),
    titleLarge = style(20, 26, FontWeight.SemiBold),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.SemiBold, 0.1),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal, 0.1),
    labelLarge = style(14, 20, FontWeight.SemiBold, 0.1),
    labelMedium = style(12, 16, FontWeight.Medium, 0.3),
    labelSmall = style(11, 14, FontWeight.Medium, 0.4)
)
