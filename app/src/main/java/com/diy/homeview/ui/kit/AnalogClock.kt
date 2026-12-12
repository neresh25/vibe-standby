package com.diy.homeview.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.diy.homeview.ui.theme.InterDisplay
import kotlin.math.cos
import kotlin.math.sin

/**
 * All sizes below are fractions of the dial radius, so one style works at any clock size.
 * Angles are in degrees clockwise from 12 o'clock.
 */
data class HandStyle(
    val color: Color,
    val widthFraction: Float,
    val lengthFraction: Float,
    val tailFraction: Float = 0f,
    val shadow: Boolean = true,
    /** If set, the hand tapers from [widthFraction] at the pivot to this width at the tip (both ends rounded). */
    val tipWidthFraction: Float? = null,
)

/** Soft relief for numerals: a light edge up-left, a dark edge down-right. */
data class Emboss(val light: Color, val dark: Color)

data class NumeralStyle(
    /** Hour position (1..12) to the label drawn there. */
    val labels: Map<Int, String>,
    val sizeFraction: Float,
    val radiusFraction: Float,
    val color: Color,
    val weight: FontWeight = FontWeight.Medium,
    val emboss: Emboss? = null,
    /** Per-hour override of [radiusFraction], for faces whose numerals are not all the same distance out. */
    val radiusOverrides: Map<Int, Float> = emptyMap(),
    /** Horizontal squeeze. 0.8 gives tall, narrow digits. 1 = normal width. */
    val scaleX: Float = 1f,
)

data class ClockStyle(
    val ticks: Boolean = false,
    val tickColor: Color = Color.White,
    /** Only the 12 hour marks, short and thick (the Home Modular clock tile). */
    val hourTicksOnly: Boolean = false,
    val numerals: NumeralStyle? = null,
    val hour: HandStyle,
    val minute: HandStyle,
    val second: HandStyle? = null,
    /** Draws a filled bead at the centre in the seconds-hand colour (Embossed face). */
    val secondRing: Boolean = false,
    val capColor: Color? = null,
    val capRadiusFraction: Float = 0.028f,
)

/**
 * Analog clock drawn on a Canvas. [timeMillis] is read while drawing, so a live clock redraws
 * every frame without recomposing. The seconds hand moves continuously (sweeps), it does not tick.
 * Every hand has a soft shadow. Give it a square size, for example Modifier.size(360.dp).
 */
@Composable
fun AnalogClock(
    timeMillis: () -> Long,
    style: ClockStyle,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer(cacheSize = 24)
    // Two layers. The dial (numerals, ticks) never reads the time, so Compose keeps it cached and does not
    // redraw it. Only the hands layer reads the time and redraws every frame.
    Box(modifier) {
        // The dial is also kept as a texture: without it the render thread re-traced the big numerals and 60 ticks on
        // every tick of the second hand (S23: about 7 ms per frame).
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
            val radius = size.minDimension / 2f
            style.numerals?.let { drawNumerals(measurer, it, radius, center) }
            if (style.ticks) drawTicks(style.tickColor, radius, center, style.hourTicksOnly)
        }
        Canvas(Modifier.fillMaxSize()) { drawHands(timeMillis, style) }
    }
}

private fun DrawScope.drawHands(timeMillis: () -> Long, style: ClockStyle) {
    run {
        val radius = size.minDimension / 2f
        val c = center

        val t = localDayMillis(timeMillis())
        val seconds = (t % 60_000L) / 1000f
        val minutes = (t % 3_600_000L) / 60_000f
        val hours = (t % 43_200_000L) / 3_600_000f

        drawHand(c, radius, hours * 30f, style.hour)
        drawHand(c, radius, minutes * 6f, style.minute)
        style.second?.let {
            drawHand(c, radius, seconds * 6f, it)
            if (style.secondRing) {
                // Filled bead at the pivot in the seconds-hand colour. The cap colour is drawn on top as a small dot.
                drawCircle(it.color, radius * 0.042f, c)
            }
        }
        style.capColor?.let { drawCircle(it, radius * style.capRadiusFraction, c) }
    }
}

private fun DrawScope.drawTicks(color: Color, radius: Float, center: Offset, hourOnly: Boolean) {
    for (i in 0 until 60) {
        val major = i % 5 == 0
        if (hourOnly && !major) continue
        val rad = Math.toRadians(i * 6.0)
        val dir = Offset(sin(rad).toFloat(), -cos(rad).toFloat())
        val outer = radius * 0.98f
        val inner = outer - radius * if (hourOnly) 0.13f else if (major) 0.10f else 0.045f
        drawLine(
            color = color.copy(alpha = if (major) 0.95f else 0.55f),
            start = center + dir * inner,
            end = center + dir * outer,
            strokeWidth = (radius * if (hourOnly) 0.04f else if (major) 0.012f else 0.006f).coerceAtLeast(1f),
            cap = if (hourOnly) StrokeCap.Round else StrokeCap.Butt,
        )
    }
}

private fun DrawScope.drawNumerals(measurer: TextMeasurer, n: NumeralStyle, radius: Float, center: Offset) {
    val fontPx = radius * n.sizeFraction
    val textStyle = TextStyle(
        fontFamily = InterDisplay,
        fontSize = fontPx.toSp(),
        fontWeight = n.weight,
    )
    for ((hour, label) in n.labels) {
        val rad = Math.toRadians(hour * 30.0)
        val distance = radius * (n.radiusOverrides[hour] ?: n.radiusFraction)
        val pos = center + Offset(sin(rad).toFloat(), -cos(rad).toFloat()) * distance
        val layout = measurer.measure(label, textStyle)
        val topLeft = pos - Offset(layout.size.width / 2f, layout.size.height / 2f)
        val e = n.emboss
        withTransform({ scale(n.scaleX, 1f, pivot = pos) }) {
            if (e != null) {
                val d = radius * 0.007f
                drawText(layout, color = e.light, topLeft = topLeft + Offset(-d, -d))
                drawText(layout, color = e.dark, topLeft = topLeft + Offset(d, d))
            }
            drawText(layout, color = n.color, topLeft = topLeft)
        }
    }
}

/** A bar that is [baseWidth] thick at [start] and [tipWidth] thick at [end], with round ends. */
private fun DrawScope.drawTaperedHand(
    color: Color,
    start: Offset,
    end: Offset,
    dir: Offset,
    baseWidth: Float,
    tipWidth: Float,
    offset: Offset,
) {
    val perp = Offset(-dir.y, dir.x)
    val s = start + offset
    val e = end + offset
    val a = s + perp * (baseWidth / 2f)
    val b = s - perp * (baseWidth / 2f)
    val c = e - perp * (tipWidth / 2f)
    val d = e + perp * (tipWidth / 2f)
    val path = Path().apply {
        moveTo(a.x, a.y)
        lineTo(d.x, d.y)
        lineTo(c.x, c.y)
        lineTo(b.x, b.y)
        close()
    }
    drawPath(path, color)
    drawCircle(color, baseWidth / 2f, s)
    drawCircle(color, tipWidth / 2f, e)
}

private fun DrawScope.drawHand(center: Offset, radius: Float, angleDeg: Float, hand: HandStyle) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val dir = Offset(sin(rad).toFloat(), -cos(rad).toFloat())
    val end = center + dir * (radius * hand.lengthFraction)
    val start = center - dir * (radius * hand.tailFraction)
    val width = (radius * hand.widthFraction).coerceAtLeast(1.5f)

    val tip = hand.tipWidthFraction
    if (tip != null) {
        val tipWidth = (radius * tip).coerceAtLeast(1.5f)
        if (hand.shadow) {
            drawTaperedHand(Color.Black.copy(alpha = 0.16f), start, end, dir, width * 1.08f, tipWidth * 1.08f, Offset(0f, radius * 0.006f))
        }
        drawTaperedHand(hand.color, start, end, dir, width, tipWidth, Offset.Zero)
        return
    }

    if (hand.shadow) {
        // A tight, faint shadow just below the hand (no wider than the hand itself, so there is no halo).
        val offset = Offset(0f, radius * 0.006f)
        drawLine(
            color = Color.Black.copy(alpha = 0.16f),
            start = start + offset,
            end = end + offset,
            strokeWidth = width * 1.08f,
            cap = StrokeCap.Round,
        )
    }
    drawLine(hand.color, start, end, strokeWidth = width, cap = StrokeCap.Round)
}
