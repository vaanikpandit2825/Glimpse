package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme

@Composable
fun GlimpseDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(vertical = 10.dp)
            .width(36.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(GlimpseTheme.colors.hairlineStrong)
    )
}

/** Contextual modal sheet (person details, filters, pickers). Springy and swipe-dismissible. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlimpseModalSheet(
    onDismiss: () -> Unit,
    skipPartiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        containerColor = GlimpseTheme.colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { GlimpseDragHandle() },
        tonalElevation = 0.dp,
        content = {
            androidx.compose.foundation.layout.Column(
                Modifier.navigationBarsPadding(),
                content = content
            )
        }
    )
}
