package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.glimpse.domain.Freshness
import com.example.glimpse.ui.theme.GlimpseTheme

/** First letters of up to two words, uppercased. Pure, unit-tested. */
fun initialsOf(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }

/** Profile photo with initials fallback and an optional presence ring. */
@Composable
fun GlimpseAvatar(
    name: String,
    photoUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    presence: Freshness? = null,
) {
    val c = GlimpseTheme.colors
    val ring = when (presence) {
        null -> Modifier
        else -> Modifier.border(BorderStroke(2.dp, presence.dotColor()), CircleShape)
    }
    Box(
        modifier = modifier.size(size).then(ring).clip(CircleShape).background(c.accentSoft),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape)
            )
        } else {
            Text(initialsOf(name), style = MaterialTheme.typography.titleSmall, color = c.onAccentSoft)
        }
    }
}
