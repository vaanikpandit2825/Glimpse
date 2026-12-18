package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme
import com.example.glimpse.ui.theme.rememberGlimpseHaptics

/** Standard list row: leading slot, title/subtitle, trailing slot (chevron by default if tappable). */
@Composable
fun GlimpseListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    destructive: Boolean = false,
) {
    val c = GlimpseTheme.colors
    val haptics = rememberGlimpseHaptics()
    val base = if (onClick != null) {
        modifier.clickable { haptics.tick(); onClick() }
    } else modifier
    Row(
        modifier = base
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (leading != null) leading()
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (destructive) c.safety else c.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.textDisabled,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun GlimpseDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = GlimpseTheme.colors.hairline)
}

/** Round tinted icon badge used as a row's leading element. */
@Composable
fun GlimpseIconBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    tone: GlimpseTone = GlimpseTone.Accent,
) {
    val (bg, fg) = tone.colors()
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .size(40.dp)
            .androidxClipBg(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
    }
}

private fun Modifier.androidxClipBg(color: androidx.compose.ui.graphics.Color): Modifier =
    this
        .then(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
        .then(Modifier.background(color))
