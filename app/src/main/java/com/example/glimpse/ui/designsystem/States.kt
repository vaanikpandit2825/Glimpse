package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme

/** Calm, purposeful empty state: icon, one-line title, one sentence of guidance, optional action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = GlimpseTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(c.accentSoft),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = c.onAccentSoft, modifier = Modifier.size(30.dp)) }
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            GlimpseButton(actionLabel, onAction, style = GlimpseButtonStyle.Tonal)
        }
    }
}

/** Error state with a retry. Never leave the user on a dead end. */
@Composable
fun ErrorState(
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String = "Something went wrong",
    icon: ImageVector = Icons.Rounded.ErrorOutline,
) {
    val c = GlimpseTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(c.safetySoft),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = c.onSafetySoft, modifier = Modifier.size(30.dp)) }
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
        if (onRetry != null) GlimpseButton("Try again", onRetry, style = GlimpseButtonStyle.Secondary)
    }
}

@Composable
fun OfflineState(modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) = ErrorState(
    title = "You're offline",
    message = "Check your connection. Location sharing and alerts pause until you're back online.",
    onRetry = onRetry,
    modifier = modifier,
    icon = Icons.Rounded.CloudOff
)

/** Thin inline banner for non-blocking status ("Sharing is paused"). */
@Composable
fun InlineBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: GlimpseTone = GlimpseTone.Warning,
    icon: ImageVector? = null,
) {
    val (bg, fg) = tone.colors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.weight(1f))
    }
}

/** Centered full-area wrapper for loading/empty/error content. */
@Composable
fun CenteredContent(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
