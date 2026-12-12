package com.diy.homeview.screens.faces

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.diy.homeview.R
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.RubikFamily
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The look choices of a Clock style, packed into 9 bits so they travel inside a [ClockVariant]: bit 0 background
 * (0 = black, 1 = the swatch colour), bits 1-2 weight and bits 3-4 shape (Stacked, Shape and Outline only), bits 5-8 the
 * colour of the numbers ([numbers]: 0 automatic, 1 white, 2 and up the swatches in order).
 */
data class ClockOptions(val blackBackground: Boolean = true, val weight: Int = 2, val shape: Int = 0, val numbers: Int = 0) {
    fun pack(): Int =
        (if (blackBackground) 0 else 1) or (weight.coerceIn(0, 2) shl 1) or (shape.coerceIn(0, 2) shl 3) or
            (numbers.coerceIn(0, MaxNumbers) shl 5)
    val fontWeight: FontWeight get() = FontWeight(WEIGHTS[weight.coerceIn(0, 2)])

    companion object {
        val WEIGHTS = intArrayOf(300, 700, 900)
        /** String resources for the option pills, in code order. */
        val WeightNameRes = listOf(R.string.faces_weight_light, R.string.faces_weight_bold, R.string.faces_weight_black)
        val ShapeNameRes = listOf(R.string.faces_shape_circle, R.string.faces_shape_rounded, R.string.faces_shape_flower)
        val BackgroundNameRes = listOf(R.string.faces_background_black, R.string.faces_background_colour)

        const val NumbersAuto = 0
        const val NumbersWhite = 1

        /** The highest [numbers] code: white, then one per swatch. */
        val MaxNumbers: Int get() = 1 + ClockSwatches.size

        /** Black background, Black weight, circle: the look of the reference pictures (Stacked, Shape, Outline). */
        val Default = ClockOptions().pack()

        /**
         * What a style starts with. Stacked, Shape and Outline start on black; the older four always painted their
         * swatch as the background, so they start on "Colour" and look exactly as they did before this choice existed.
         */
        fun defaultFor(style: Int): Int =
            if (ClockFaceStyle.entries.getOrNull(style)?.usesOptions == true) Default else ClockOptions(blackBackground = false).pack()

        /** The colour a [numbers] code stands for; null = automatic. */
        fun numbersColour(code: Int): Color? = when {
            code <= NumbersAuto -> null
            code == NumbersWhite -> Color.White
            else -> ClockSwatches.getOrNull(code - 2)?.background
        }

        fun unpack(bits: Int) = ClockOptions(
            blackBackground = bits and 1 == 0,
            weight = (bits shr 1) and 3,
            shape = (bits shr 3) and 3,
            numbers = ((bits shr 5) and 15).coerceAtMost(MaxNumbers),
        )
    }
}

// Art: the Rubik digit sizes and the shapes of the Stacked, Outline and Shape clocks (no HvType style is this big).
private const val StackedDigitsSp = 430
private const val ShapeDigitsSp = 300
private val ShapeSize = 430.dp
private val ShapeGap = 36.dp
private val OutlineStroke = 7.dp

private class HourMinute(val hour: String, val minute: String)

@Composable
private fun rememberHourMinute(timeMillis: () -> Long): HourMinute {
    // "H:mm" or "h:mm" by the phone's 12/24-hour setting (no AM/PM on the big clock).
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    // Only changes when the minute changes, so nothing recomposes in between.
    val text by remember(timeMillis, is24) {
        derivedStateOf {
            val t = Instant.ofEpochMilli(timeMillis()).atZone(ZoneId.systemDefault()).toLocalTime()
            val h = if (is24) t.hour else if (t.hour % 12 == 0) 12 else t.hour % 12
            "$h:%02d".format(t.minute)
        }
    }
    val parts = text.split(":")
    return remember(text) { HourMinute(parts[0], parts[1]) }
}

private fun digitsStyle(sizeSp: Int, weight: FontWeight, color: Color) = TextStyle(
    fontFamily = RubikFamily,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    color = color,
    textAlign = TextAlign.Center,
    letterSpacing = (-0.02).em,
    lineHeight = (sizeSp * 0.8f).sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    fontFeatureSettings = "tnum",
)

// ---------------------------------------------------------------------------------------------------------------
// Stacked: hour over minutes, huge

@Composable
internal fun StackedBody(look: ClockLook, o: ClockOptions, timeMillis: () -> Long) {
    val hm = rememberHourMinute(timeMillis)
    val color = look.ink
    val style = digitsStyle(StackedDigitsSp, o.fontWeight, color)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
            Digits(hm.hour, style)
            Digits(hm.minute, style)
        }
        DateLabel(color.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Outline: filled hour, hollow minutes

@Composable
internal fun OutlineBody(look: ClockLook, o: ClockOptions, timeMillis: () -> Long) {
    val hm = rememberHourMinute(timeMillis)
    val color = look.ink
    val strokePx = with(LocalDensity.current) { OutlineStroke.toPx() }
    val filled = digitsStyle(StackedDigitsSp, o.fontWeight, color)
    val hollow = filled.copy(drawStyle = Stroke(width = strokePx))
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
            Digits(hm.hour, filled)
            Digits(hm.minute, hollow)
        }
        DateLabel(color.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Shape: the hour inside a coloured shape, minutes beside it

@Composable
internal fun ShapeBody(look: ClockLook, o: ClockOptions, timeMillis: () -> Long) {
    val hm = rememberHourMinute(timeMillis)
    val color = look.ink
    val hole = look.background
    val shapeHour = @Composable {
        Box(Modifier.size(ShapeSize), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawShape(o.shape, color) }
            Text(hm.hour, style = digitsStyle(ShapeDigitsSp, o.fontWeight, hole))
        }
    }
    Box(Modifier.fillMaxSize()) {
        // Sideways the minutes sit beside the shape; upright (too narrow for both) under it.
        if (com.diy.homeview.ui.canvas.LocalCanvas.current.isPortrait) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ShapeGap)) {
                shapeHour()
                Digits(hm.minute, digitsStyle(ShapeDigitsSp, o.fontWeight, color))
            }
        } else {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShapeGap)) {
                shapeHour()
                Text(hm.minute, style = digitsStyle(ShapeDigitsSp, o.fontWeight, color))
            }
        }
        DateLabel(color.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

private fun DrawScope.drawShape(shape: Int, color: Color) {
    when (shape) {
        1 -> drawRoundRect(color, Offset.Zero, size, CornerRadius(size.minDimension * 0.30f))
        2 -> {
            // A flower: the radius swells and dips 8 times round the circle.
            val path = Path()
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f
            val steps = 240
            for (i in 0..steps) {
                val a = (2 * PI * i / steps).toFloat()
                val rr = r * (0.88f + 0.12f * cos(8f * a))
                val x = c.x + rr * cos(a)
                val y = c.y + rr * sin(a)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
        }
        else -> drawCircle(color, size.minDimension / 2f, center = Offset(size.width / 2f, size.height / 2f))
    }
}

/**
 * One line of big digits in a box exactly as tall as the digits (about 0.72 of the font size). The font's own line
 * height is much taller, and the text is allowed to overflow the box, centred on it.
 */
@Composable
private fun Digits(text: String, style: TextStyle) {
    val height = style.fontSize.value * 0.72f
    Box(Modifier.height(height.dp), contentAlignment = Alignment.Center) {
        Text(text, style = style, modifier = Modifier.wrapContentHeight(align = Alignment.CenterVertically, unbounded = true))
    }
}
