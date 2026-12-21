package com.example.glimpse.ui.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.glimpse.domain.Freshness
import com.example.glimpse.ui.theme.GlimpseTheme

enum class GlimpseTone {
    Neutral, Accent, Safety, Success, Warning;

    @Composable
    fun colors(): Pair<Color, Color> {
        val c = GlimpseTheme.colors
        return when (this) {
            Neutral -> c.surfaceSunken to c.textSecondary
            Accent -> c.accentSoft to c.onAccentSoft
            Safety -> c.safetySoft to c.onSafetySoft
            Success -> c.accentSoft to c.live
            Warning -> c.warningSoft to c.onWarningSoft
        }
    }
}

/** Small pill label ("Sharing", "Paused", "Overdue"). */
@Composable
fun GlimpseChip(text: String, modifier: Modifier = Modifier, tone: GlimpseTone = GlimpseTone.Neutral) {
    val (bg, fg) = tone.colors()
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun Freshness.dotColor(): Color {
    val c = GlimpseTheme.colors
    return when (this) {
        Freshness.LIVE -> c.live
        Freshness.RECENT -> c.recent
        Freshness.STALE, Freshness.UNKNOWN -> c.offline
    }
}

/** Presence dot. Pulses gently only while LIVE. */
@Composable
fun FreshnessDot(freshness: Freshness, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 10.dp) {
    val color = freshness.dotColor()
    val alpha = if (freshness == Freshness.LIVE) {
        val t = rememberInfiniteTransition(label = "livePulse")
        t.animateFloat(
            initialValue = 1f, targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "liveAlpha"
        ).value
    } else 1f
    Box(modifier.size(size).alpha(alpha).clip(CircleShape).background(color))
}

/** Dot plus text, e.g. "Live" or "12 min ago". */
@Composable
fun FreshnessLabel(ageMillis: Long?, modifier: Modifier = Modifier) {
    val f = Freshness.of(ageMillis)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FreshnessDot(f, size = 8.dp)
        Text(
            text = Freshness.label(ageMillis),
            style = MaterialTheme.typography.labelMedium,
            color = GlimpseTheme.colors.textSecondary
        )
    }
}
