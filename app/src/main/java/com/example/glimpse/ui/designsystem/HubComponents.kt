package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme

/** Small caption above a group of rows. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = GlimpseTheme.colors.textSecondary,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)
    )
}

/** A card holding rows separated by hairlines. Use [HubRow] inside. */
@Composable
fun GroupedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlimpseCard(
        modifier = modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        content = content
    )
}

/** Navigation row with a tinted icon badge. Pass [showDivider] = false on the last row. */
@Composable
fun HubRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: GlimpseTone = GlimpseTone.Accent,
    badge: String? = null,
    showDivider: Boolean = true,
) {
    Column(modifier) {
        GlimpseListRow(
            title = title,
            subtitle = subtitle,
            leading = { GlimpseIconBadge(icon, tone = tone) },
            trailing = if (badge != null) ({ GlimpseChip(badge, tone = GlimpseTone.Accent) }) else null,
            onClick = onClick
        )
        if (showDivider) GlimpseDivider(Modifier.padding(start = 70.dp))
    }
}

/** Scrolling page for a root destination: large title, then content items. */
@Composable
fun HubPage(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        item { LargeTitle(title = title, subtitle = subtitle) }
        content()
    }
}

/** Two equal tonal action tiles in a row (e.g. Add person / My code). */
@Composable
fun ActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlimpseCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(16.dp)) {
        GlimpseIconBadge(icon)
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = GlimpseTheme.colors.textPrimary,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
fun ActionTileRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}
