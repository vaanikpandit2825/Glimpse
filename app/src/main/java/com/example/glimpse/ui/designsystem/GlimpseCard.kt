package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme

/**
 * Rounded card with a subtle light-mode shadow. Pass [onClick] to make the whole card tappable with a ripple.
 */
@Composable
fun GlimpseCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val c = GlimpseTheme.colors
    val shape = MaterialTheme.shapes.large
    val inner: @Composable () -> Unit = {
        Column(Modifier.padding(contentPadding), content = content)
    }
    if (onClick != null) {
        Surface(
            onClick = onClick, modifier = modifier, shape = shape, color = c.surface.copy(alpha = 0.95f),
            border = BorderStroke(1.dp, c.hairline.copy(alpha = 0.75f)), shadowElevation = if (c.isDark) 0.dp else 3.dp, content = inner
        )
    } else {
        Surface(
            modifier = modifier, shape = shape, color = c.surface.copy(alpha = 0.95f),
            border = BorderStroke(1.dp, c.hairline.copy(alpha = 0.75f)), shadowElevation = if (c.isDark) 0.dp else 3.dp, content = inner
        )
    }
}
