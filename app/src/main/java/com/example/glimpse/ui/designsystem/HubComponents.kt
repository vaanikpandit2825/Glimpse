package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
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
        text = text,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = GlimpseTheme.colors.textPrimary,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp)
    )
}

/** A card holding rows separated by hairlines. Use [HubRow] inside. */
@Composable
fun GroupedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = GlimpseTheme.colors.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, GlimpseTheme.colors.hairline.copy(alpha = 0.7f)),
        shadowElevation = if (GlimpseTheme.colors.isDark) 0.dp else 3.dp
    ) { Column(Modifier.padding(vertical = 4.dp), content = content) }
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
        modifier = modifier.fillMaxSize().background(coastalCanvasBrush()),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(title, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, color = GlimpseTheme.colors.textPrimary)
                if (!subtitle.isNullOrBlank()) Text(subtitle, fontSize = 13.sp, color = GlimpseTheme.colors.textSecondary)
            }
        }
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
