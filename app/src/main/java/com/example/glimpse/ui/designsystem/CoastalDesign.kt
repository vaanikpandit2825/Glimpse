package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.ui.theme.GlimpseTheme

@Composable
fun coastalCanvasBrush(): Brush {
    val c = GlimpseTheme.colors
    return if (c.isDark) {
        Brush.verticalGradient(
            0f to Color(0xFF14283C),
            0.28f to c.canvas,
            0.82f to c.canvas,
            1f to Color(0xFF1B2038)
        )
    } else {
        Brush.verticalGradient(
            0f to Color(0xFFE8F4FA),
            0.25f to c.canvas,
            0.76f to c.canvas,
            1f to Color(0xFFE9EBFA)
        )
    }
}

object CoastalShieldShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.035f)
            cubicTo(w * 0.62f, h * 0.035f, w * 0.77f, h * 0.095f, w * 0.89f, h * 0.14f)
            cubicTo(w * 0.95f, h * 0.16f, w * 0.96f, h * 0.20f, w * 0.96f, h * 0.28f)
            lineTo(w * 0.95f, h * 0.49f)
            cubicTo(w * 0.93f, h * 0.71f, w * 0.73f, h * 0.88f, w * 0.54f, h * 0.97f)
            cubicTo(w * 0.515f, h * 0.985f, w * 0.485f, h * 0.985f, w * 0.46f, h * 0.97f)
            cubicTo(w * 0.27f, h * 0.88f, w * 0.07f, h * 0.71f, w * 0.05f, h * 0.49f)
            lineTo(w * 0.04f, h * 0.28f)
            cubicTo(w * 0.04f, h * 0.20f, w * 0.05f, h * 0.16f, w * 0.11f, h * 0.14f)
            cubicTo(w * 0.23f, h * 0.095f, w * 0.38f, h * 0.035f, w * 0.5f, h * 0.035f)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun CoastalShield(modifier: Modifier = Modifier, textSize: TextUnit = 14.sp) {
    Box(
        modifier = modifier.clip(CoastalShieldShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFE9435B), Color(0xFFB51637))))
            .border(1.dp, Color.White.copy(alpha = 0.62f), CoastalShieldShape),
        contentAlignment = Alignment.Center
    ) {
        Text("SOS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = textSize)
    }
}
