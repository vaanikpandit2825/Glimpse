package com.example.glimpse.ui.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseMotion
import com.example.glimpse.ui.theme.GlimpseTheme
import com.example.glimpse.ui.theme.rememberGlimpseHaptics

enum class GlimpseButtonStyle { Primary, Secondary, Tonal, Destructive, Text }

/**
 * The one button. Press scales slightly (interruptible spring), fires a light haptic, shows an
 * inline spinner while [loading], and keeps a 52dp (>= 48dp) touch target.
 */
@Composable
fun GlimpseButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlimpseButtonStyle = GlimpseButtonStyle.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val c = GlimpseTheme.colors
    val haptics = rememberGlimpseHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.97f else 1f,
        animationSpec = GlimpseMotion.press(),
        label = "buttonScale"
    )
    val active = enabled && !loading
    val shape = RoundedCornerShape(26.dp)
    val m = modifier
        .heightIn(min = 52.dp)
        .graphicsLayer { scaleX = scale; scaleY = scale }
    val padding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    val click = { haptics.press(); onClick() }

    val content: @Composable RowScope.(Color) -> Unit = { tint ->
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = tint
            )
            Spacer(Modifier.width(10.dp))
        } else if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
        if (trailingIcon != null && !loading) {
            Spacer(Modifier.width(8.dp))
            Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }

    when (style) {
        GlimpseButtonStyle.Primary, GlimpseButtonStyle.Destructive -> {
            val bg = if (style == GlimpseButtonStyle.Primary) c.accent else c.safety
            val fg = if (style == GlimpseButtonStyle.Primary) c.onAccent else c.onSafety
            Button(
                onClick = click, modifier = m, enabled = active, shape = shape,
                interactionSource = source, contentPadding = padding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = bg, contentColor = fg,
                    disabledContainerColor = if (loading) bg else c.surfaceSunken,
                    disabledContentColor = if (loading) fg else c.textDisabled
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)
            ) { content(fg) }
        }
        GlimpseButtonStyle.Tonal -> Button(
            onClick = click, modifier = m, enabled = active, shape = shape,
            interactionSource = source, contentPadding = padding,
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accentSoft, contentColor = c.onAccentSoft,
                disabledContainerColor = c.surfaceSunken, disabledContentColor = c.textDisabled
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)
        ) { content(c.onAccentSoft) }
        GlimpseButtonStyle.Secondary -> OutlinedButton(
            onClick = click, modifier = m, enabled = active, shape = shape,
            interactionSource = source, contentPadding = padding,
            border = BorderStroke(1.dp, if (active) c.hairlineStrong else c.hairline),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = c.textPrimary, disabledContentColor = c.textDisabled
            )
        ) { content(c.textPrimary) }
        GlimpseButtonStyle.Text -> TextButton(
            onClick = click, modifier = m, enabled = active, shape = shape,
            interactionSource = source, contentPadding = padding,
            colors = ButtonDefaults.textButtonColors(
                contentColor = c.accent, disabledContentColor = c.textDisabled
            )
        ) { content(c.accent) }
    }
}
