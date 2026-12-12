package com.diy.homeview.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import com.diy.homeview.data.weather.WeatherCondition

/**
 * Weather glyphs with depth (our own art): a sun lit from the top left with a warm glow, a moon with a
 * soft halo, clouds shaded white to cool grey with a faint shadow under them, and rain as glossy drops.
 * Square size.
 */
@Composable
fun WeatherIcon(condition: WeatherCondition, modifier: Modifier = Modifier, isDay: Boolean = true) {
    Canvas(modifier) {
        val s = size.minDimension
        when (condition) {
            WeatherCondition.Sunny -> if (isDay) sun(Offset(s / 2, s / 2), s * 0.5f) else moon(Offset(s / 2, s / 2), s * 0.62f)
            WeatherCondition.PartlyCloudy -> {
                if (isDay) sun(Offset(s * 0.36f, s * 0.36f), s * 0.42f) else moon(Offset(s * 0.36f, s * 0.36f), s * 0.48f)
                cloud(Offset(s * 0.56f, s * 0.62f), s * 0.80f, Bright)
            }
            WeatherCondition.Cloudy -> {
                cloud(Offset(s * 0.38f, s * 0.42f), s * 0.62f, Grey, alpha = 0.85f)
                cloud(Offset(s * 0.54f, s * 0.60f), s * 0.88f, Bright)
            }
            WeatherCondition.Rain -> {
                cloud(Offset(s / 2, s * 0.42f), s * 0.95f, Grey)
                for (i in 0..2) drop(Offset(s * (0.30f + 0.20f * i), s * (0.80f + (i % 2) * 0.06f)), s * 0.075f)
            }
        }
    }
}

private class CloudShade(val top: Color, val bottom: Color)

private val Bright = CloudShade(Color(0xFFFFFFFF), Color(0xFFD5DCE8))
private val Grey = CloudShade(Color(0xFFE4E8F0), Color(0xFF8E98AA))

private fun DrawScope.sun(center: Offset, diameter: Float) {
    val r = diameter * 0.40f
    // Warm glow, then the disc lit from the top left.
    drawCircle(
        Brush.radialGradient(listOf(Color(0x66FFC940), Color(0x00FFC940)), center, r * 1.9f),
        r * 1.9f,
        center,
    )
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFFFF3A6), Color(0xFFFFD233), Color(0xFFFFA81F)),
            center = center + Offset(-r * 0.35f, -r * 0.35f),
            radius = r * 1.5f,
        ),
        r,
        center,
    )
}

/** A crescent moon with a soft halo: one disc with a second disc cut out of it. */
private fun DrawScope.moon(center: Offset, diameter: Float) {
    val r = diameter * 0.42f
    drawCircle(Brush.radialGradient(listOf(Color(0x40FFF2C4), Color(0x00FFF2C4)), center, r * 1.8f), r * 1.8f, center)
    val a = Path().apply { addOval(Rect(center, r)) }
    val b = Path().apply { addOval(Rect(center + Offset(r * 0.55f, -r * 0.35f), r * 0.85f)) }
    drawPath(
        Path.combine(PathOperation.Difference, a, b),
        Brush.linearGradient(listOf(Color(0xFFFFF6D6), Color(0xFFF0D48A)), center - Offset(r, r), center + Offset(r, r)),
    )
}

/** Three overlapping puffs on a rounded base, shaded top to bottom, with a faint shadow below. */
private fun DrawScope.cloud(center: Offset, width: Float, shade: CloudShade, alpha: Float = 1f) {
    val s = width
    val shape = Path().apply {
        addOval(Rect(center + Offset(-s * 0.22f, s * 0.04f), s * 0.20f))
        addOval(Rect(center + Offset(s * 0.02f, -s * 0.08f), s * 0.27f))
        addOval(Rect(center + Offset(s * 0.26f, s * 0.04f), s * 0.20f))
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                Rect(center + Offset(-s * 0.42f, s * 0.04f), androidx.compose.ui.geometry.Size(s * 0.88f, s * 0.20f)),
                androidx.compose.ui.geometry.CornerRadius(s * 0.10f),
            ),
        )
    }
    translate(0f, s * 0.05f) { drawPath(shape, Color.Black.copy(alpha = 0.16f * alpha)) }
    drawPath(
        shape,
        Brush.verticalGradient(listOf(shade.top, shade.bottom), startY = center.y - s * 0.35f, endY = center.y + s * 0.26f),
        alpha = alpha,
    )
}

/** A glossy teardrop, round at the bottom, pointed at the top. */
private fun DrawScope.drop(bottomCenter: Offset, r: Float) {
    val c = bottomCenter - Offset(0f, r)
    val p = Path().apply {
        moveTo(c.x, c.y - r * 2.2f)
        cubicTo(c.x + r * 0.4f, c.y - r * 1.2f, c.x + r, c.y - r * 0.4f, c.x + r, c.y)
        cubicTo(c.x + r, c.y + r * 0.6f, c.x + r * 0.55f, c.y + r, c.x, c.y + r)
        cubicTo(c.x - r * 0.55f, c.y + r, c.x - r, c.y + r * 0.6f, c.x - r, c.y)
        cubicTo(c.x - r, c.y - r * 0.4f, c.x - r * 0.4f, c.y - r * 1.2f, c.x, c.y - r * 2.2f)
        close()
    }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFA6E3FF), Color(0xFF2E9BF0)), startY = c.y - r * 2.2f, endY = c.y + r))
    drawCircle(Color.White.copy(alpha = 0.55f), r * 0.28f, c + Offset(-r * 0.35f, -r * 0.2f))
}
