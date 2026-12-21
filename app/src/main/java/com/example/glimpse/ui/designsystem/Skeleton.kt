package com.example.glimpse.ui.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme

/** Placeholder block with a slow breathing fade (cheaper than a moving gradient). */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, width: Dp? = null, height: Dp = 14.dp, circle: Boolean = false) {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a = t.animateFloat(
        initialValue = 0.5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeletonAlpha"
    ).value
    val shape = if (circle) CircleShape else RoundedCornerShape(6.dp)
    val sized = if (width != null) modifier.width(width) else modifier
    androidx.compose.foundation.layout.Box(
        sized.height(height).alpha(a).clip(shape).background(GlimpseTheme.colors.surfaceSunken)
    )
}

/** Skeleton shaped like a [GlimpseListRow] with an avatar. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SkeletonBox(modifier = Modifier.size(44.dp), height = 44.dp, width = 44.dp, circle = true)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(width = 150.dp, height = 14.dp)
            SkeletonBox(width = 100.dp, height = 12.dp)
        }
    }
}

@Composable
fun SkeletonList(count: Int = 5, modifier: Modifier = Modifier) {
    Column(modifier) { repeat(count) { SkeletonRow() } }
}
