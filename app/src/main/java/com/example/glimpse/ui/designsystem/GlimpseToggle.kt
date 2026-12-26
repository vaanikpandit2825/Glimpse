package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme
import com.example.glimpse.ui.theme.rememberGlimpseHaptics

/** The one switch. Track and thumb come from theme roles so it is equally readable in light and dark. */
@Composable
fun GlimpseSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = GlimpseTheme.colors
    val haptics = rememberGlimpseHaptics()
    Switch(
        checked = checked,
        onCheckedChange = { haptics.tick(); onCheckedChange(it) },
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent,
            checkedTrackColor = c.accent,
            uncheckedThumbColor = c.textSecondary,
            uncheckedTrackColor = c.surfaceSunken,
            uncheckedBorderColor = c.hairlineStrong,
            disabledCheckedTrackColor = c.accent.copy(alpha = 0.4f),
            disabledUncheckedTrackColor = c.surfaceSunken
        )
    )
}

/** A settings row with an icon badge, title, short subtitle and a switch. */
@Composable
fun GlimpseToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tone: GlimpseTone = GlimpseTone.Accent,
) {
    GlimpseListRow(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        leading = if (icon != null) ({ GlimpseIconBadge(icon, tone = tone) }) else null,
        trailing = { GlimpseSwitch(checked, onCheckedChange, enabled) },
        onClick = if (enabled) ({ onCheckedChange(!checked) }) else null
    )
}

/** Small selectable pill for choosing one value from a few (durations, time windows). */
@Composable
fun GlimpseChoicePill(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = GlimpseTheme.colors
    val haptics = rememberGlimpseHaptics()
    val shape = RoundedCornerShape(50)
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) c.onAccent else if (enabled) c.textPrimary else c.textDisabled,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (selected) c.accent else c.surfaceSunken)
            .border(1.dp, if (selected) c.accent else c.hairline, shape)
            .clickable(enabled = enabled) { haptics.tick(); onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}
