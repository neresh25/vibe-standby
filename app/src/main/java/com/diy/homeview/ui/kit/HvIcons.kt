package com.diy.homeview.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvElevation
import kotlin.math.cos
import kotlin.math.sin

/**
 * Our own icon set, drawn in code so every corner is rounded (Material's stock icons have sharp corners).
 * All glyphs are drawn on a 24 x 24 grid and scale to any size.
 */
enum class Glyph {
    // Now Playing
    Play, Pause, Previous, Next, Quote, Queue, Note, Speaker, Output, More, Back, Forward, Ambient,

    // Home
    ChevronUp, ChevronDown, Light, Fan, LockClosed, LockOpen, Moon, Sun, House, Mic, Grid, Close, Camera,

    // Calendar, Weather, Timer
    ChevronLeft, ChevronRight, Clock, Plus, Sunset, Wind, Droplet, Aqi, Rain,

    // Ride Home
    Car, Tuk, Bike, Refresh,

    // Shared
    Location, Check, Earbuds, Settings,
}

@Composable
fun GlyphIcon(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    tint: Color = HvColors.textPrimary,
) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        withTransform({ scale(s, s, pivot = Offset.Zero) }) { drawGlyph(glyph, tint) }
    }
}

/**
 * A tappable glyph with the springy press. With [glass] = true it sits on a round glass button,
 * otherwise it is a bare glyph (transport controls, lyrics, queue).
 */
@Composable
fun GlyphButton(
    glyph: Glyph,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    tint: Color = HvColors.textPrimary,
    glass: Boolean = false,
    /** Bare buttons only: draw the glyph smaller than the touch area, so a small glyph still has a 48 dp target. */
    glyphSize: Dp = size,
) {
    val described = modifier.semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    if (glass) {
        GlassTile(described.size(size), shape = CircleShape, onClick = onClick, variant = Glass.Prominent) {
            GlyphIcon(glyph, Modifier.align(Alignment.Center), size = size * 0.5f, tint = tint)
        }
    } else {
        Box(described.size(size).pressScale(onClick = onClick), contentAlignment = Alignment.Center) {
            GlyphIcon(glyph, size = glyphSize, tint = tint)
        }
    }
}

private fun poly(vararg p: Pair<Float, Float>) = Path().apply {
    moveTo(p[0].first, p[0].second)
    for (i in 1 until p.size) lineTo(p[i].first, p[i].second)
    close()
}

/** Fill plus a round-joined stroke of the same colour: this is what rounds the corners of a polygon. */
private fun DrawScope.roundedFill(path: Path, color: Color, strokeWidth: Float) {
    drawPath(path, color)
    drawPath(path, color, style = Stroke(width = strokeWidth, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

private fun DrawScope.line(color: Color, a: Offset, b: Offset, width: Float) =
    drawLine(color, a, b, strokeWidth = width, cap = StrokeCap.Round)

private fun DrawScope.arc(color: Color, center: Offset, radius: Float, start: Float, sweep: Float, width: Float) =
    drawArc(
        color = color,
        startAngle = start,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(width = width, cap = StrokeCap.Round),
    )

private fun DrawScope.drawGlyph(glyph: Glyph, c: Color) {
    when (glyph) {
        Glyph.Play -> roundedFill(poly(7.6f to 5.6f, 7.6f to 18.4f, 18.4f to 12f), c, 2.6f)

        Glyph.Pause -> {
            drawRoundRect(c, Offset(5.8f, 4.5f), Size(4.4f, 15f), CornerRadius(1.9f))
            drawRoundRect(c, Offset(13.8f, 4.5f), Size(4.4f, 15f), CornerRadius(1.9f))
        }

        Glyph.Previous -> {
            roundedFill(poly(4.2f to 12f, 10.4f to 6.6f, 10.4f to 17.4f), c, 2.2f)
            roundedFill(poly(13.2f to 12f, 19.4f to 6.6f, 19.4f to 17.4f), c, 2.2f)
        }

        Glyph.Next -> {
            roundedFill(poly(19.8f to 12f, 13.6f to 6.6f, 13.6f to 17.4f), c, 2.2f)
            roundedFill(poly(10.8f to 12f, 4.6f to 6.6f, 4.6f to 17.4f), c, 2.2f)
        }

        Glyph.Quote -> {
            // Speech bubble outline with a tail, and two closing-quote marks inside.
            val bubble = Path().apply {
                moveTo(8f, 3.5f)
                lineTo(16f, 3.5f)
                quadraticBezierTo(20.5f, 3.5f, 20.5f, 8f)
                lineTo(20.5f, 12.5f)
                quadraticBezierTo(20.5f, 17f, 16f, 17f)
                lineTo(14f, 17f)
                lineTo(10f, 21f)
                lineTo(9.6f, 17f)
                lineTo(8f, 17f)
                quadraticBezierTo(3.5f, 17f, 3.5f, 12.5f)
                lineTo(3.5f, 8f)
                quadraticBezierTo(3.5f, 3.5f, 8f, 3.5f)
                close()
            }
            drawPath(bubble, c, style = Stroke(1.9f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            for (cx in listOf(9.4f, 14.8f)) {
                drawCircle(c, 1.6f, Offset(cx, 9.4f))
                val tail = Path().apply {
                    moveTo(cx + 1.5f, 9.6f)
                    quadraticBezierTo(cx + 1.3f, 12.2f, cx - 0.9f, 13.4f)
                }
                drawPath(tail, c, style = Stroke(1.7f, cap = StrokeCap.Round))
            }
        }

        Glyph.Queue -> for (y in listOf(6.5f, 12f, 17.5f)) {
            drawCircle(c, 1.55f, Offset(4.8f, y))
            line(c, Offset(9f, y), Offset(20.5f, y), 2.3f)
        }

        Glyph.Note -> {
            drawOval(c, Offset(4.6f, 15f), Size(7.6f, 5.8f))
            line(c, Offset(11.8f, 17.6f), Offset(11.8f, 5f), 2.3f)
            val flag = Path().apply {
                moveTo(11.8f, 5f)
                cubicTo(13.4f, 5.4f, 18.2f, 6.6f, 17.5f, 11.6f)
            }
            drawPath(flag, c, style = Stroke(2.3f, cap = StrokeCap.Round))
        }

        Glyph.Speaker -> {
            roundedFill(
                poly(3.5f to 9.6f, 7.6f to 9.6f, 12.4f to 5.6f, 12.4f to 18.4f, 7.6f to 14.4f, 3.5f to 14.4f),
                c,
                1.7f,
            )
            arc(c, Offset(12.4f, 12f), 4.6f, -50f, 100f, 2f)
            arc(c, Offset(12.4f, 12f), 8f, -50f, 100f, 2f)
        }

        Glyph.Output -> {
            // Broadcast arcs open at the bottom, with a small triangle beneath.
            val centre = Offset(12f, 10.8f)
            drawCircle(c, 1.7f, centre)
            arc(c, centre, 5.2f, 135f, 270f, 2f)
            arc(c, centre, 9f, 135f, 270f, 2f)
            roundedFill(poly(12f to 14.6f, 8.2f to 20.6f, 15.8f to 20.6f), c, 1.5f)
        }

        Glyph.More -> for (x in listOf(5f, 12f, 19f)) drawCircle(c, 2.1f, Offset(x, 12f))

        Glyph.Ambient -> {
            // Ambient view: a small picture in the middle with four corner brackets opening out to full screen.
            drawRoundRect(c, Offset(8.6f, 8.6f), Size(6.8f, 6.8f), CornerRadius(1.6f))
            for ((x, y) in listOf(3.5f to 3.5f, 20.5f to 3.5f, 3.5f to 20.5f, 20.5f to 20.5f)) {
                val dx = if (x < 12f) 4.6f else -4.6f
                val dy = if (y < 12f) 4.6f else -4.6f
                val corner = Path().apply {
                    moveTo(x, y + dy)
                    lineTo(x, y)
                    lineTo(x + dx, y)
                }
                drawPath(corner, c, style = Stroke(2.1f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            }
        }

        Glyph.ChevronUp -> chevron(c, up = true)
        Glyph.ChevronDown -> chevron(c, up = false)

        Glyph.Light -> {
            // Ceiling pendant: cord, dome and three short rays of light.
            line(c, Offset(12f, 2.6f), Offset(12f, 6.6f), 2f)
            val dome = Path().apply {
                arcTo(Rect(4.4f, 7.4f, 19.6f, 22.6f), 180f, 180f, true)
                close()
            }
            roundedFill(dome, c, 1.4f)
            line(c, Offset(7.6f, 19f), Offset(6.4f, 21.4f), 1.9f)
            line(c, Offset(12f, 19.4f), Offset(12f, 22f), 1.9f)
            line(c, Offset(16.4f, 19f), Offset(17.6f, 21.4f), 1.9f)
        }

        Glyph.Fan -> {
            for (a in listOf(0f, 120f, 240f)) {
                withTransform({ rotate(a, Offset(12f, 12f)) }) {
                    drawOval(c, Offset(9.3f, 1.8f), Size(5.4f, 8f))
                }
            }
            drawCircle(c, 2.1f, Offset(12f, 12f))
        }

        Glyph.LockClosed -> {
            drawRoundRect(c, Offset(5f, 10.5f), Size(14f, 10.5f), CornerRadius(3f))
            shackle(c)
        }

        Glyph.LockOpen -> {
            drawRoundRect(c, Offset(5f, 10.5f), Size(14f, 10.5f), CornerRadius(3f))
            // Swing the shackle open on its right leg so the left leg lifts clear of the body.
            withTransform({ rotate(28f, Offset(15.8f, 10.5f)) }) { shackle(c) }
        }

        Glyph.Moon -> {
            val a = Path().apply { addOval(Rect(Offset(11f, 12f), 8.4f)) }
            val b = Path().apply { addOval(Rect(Offset(15.6f, 9.2f), 7.4f)) }
            val crescent = Path.combine(PathOperation.Difference, a, b)
            drawPath(crescent, c)
            drawPath(crescent, c, style = Stroke(1.2f, join = StrokeJoin.Round))
        }

        Glyph.Sun -> {
            drawCircle(c, 4.3f, Offset(12f, 12f))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                line(c, Offset(12f, 12f) + dir * 7f, Offset(12f, 12f) + dir * 9.6f, 2f)
            }
        }

        Glyph.House -> {
            val house = Path().apply {
                moveTo(12f, 3.4f)
                lineTo(20.6f, 11f)
                lineTo(18.4f, 11f)
                lineTo(18.4f, 20f)
                lineTo(5.6f, 20f)
                lineTo(5.6f, 11f)
                lineTo(3.4f, 11f)
                close()
            }
            drawPath(house, c, style = Stroke(1.9f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            drawRoundRect(c, Offset(9.9f, 13.4f), Size(4.2f, 6.6f), CornerRadius(1.2f))
        }

        Glyph.Mic -> {
            drawRoundRect(c, Offset(8.8f, 3.2f), Size(6.4f, 11f), CornerRadius(3.2f))
            arc(c, Offset(12f, 11.2f), 6.4f, 0f, 180f, 1.9f)
            line(c, Offset(12f, 17.6f), Offset(12f, 21f), 1.9f)
            line(c, Offset(8.6f, 21f), Offset(15.4f, 21f), 1.9f)
        }

        Glyph.Grid -> for (x in listOf(4f, 13.4f)) for (y in listOf(4f, 13.4f)) {
            drawRoundRect(c, Offset(x, y), Size(6.6f, 6.6f), CornerRadius(1.9f))
        }

        Glyph.Close -> {
            line(c, Offset(6.5f, 6.5f), Offset(17.5f, 17.5f), 2.7f)
            line(c, Offset(17.5f, 6.5f), Offset(6.5f, 17.5f), 2.7f)
        }

        Glyph.Camera -> {
            drawRoundRect(c, Offset(2.8f, 7.2f), Size(14.2f, 10.6f), CornerRadius(2.8f))
            roundedFill(poly(17.6f to 11.2f, 21.4f to 8.6f, 21.4f to 16.4f), c, 1.6f)
        }

        Glyph.ChevronLeft -> sideChevron(c, left = true)
        Glyph.ChevronRight -> sideChevron(c, left = false)

        Glyph.Settings -> {
            // A gear: eight short teeth around a ring, with a hole in the middle.
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                val dx = kotlin.math.cos(a).toFloat()
                val dy = kotlin.math.sin(a).toFloat()
                line(c, Offset(12f + dx * 7.4f, 12f + dy * 7.4f), Offset(12f + dx * 9.8f, 12f + dy * 9.8f), 3.2f)
            }
            drawCircle(c, 6.6f, Offset(12f, 12f), style = Stroke(2.4f))
            drawCircle(c, 2.4f, Offset(12f, 12f), style = Stroke(2f))
        }

        Glyph.Clock -> {
            drawCircle(c, 8.6f, Offset(12f, 12f), style = Stroke(2f))
            line(c, Offset(12f, 12f), Offset(12f, 7.2f), 2f)
            line(c, Offset(12f, 12f), Offset(15.4f, 13.8f), 2f)
        }

        Glyph.Plus -> {
            line(c, Offset(12f, 5f), Offset(12f, 19f), 2.8f)
            line(c, Offset(5f, 12f), Offset(19f, 12f), 2.8f)
        }

        Glyph.Sunset -> {
            arc(c, Offset(12f, 15f), 5.2f, 180f, 180f, 2f)
            line(c, Offset(3f, 15f), Offset(21f, 15f), 2f)
            line(c, Offset(12f, 5f), Offset(12f, 7.4f), 2f)
            line(c, Offset(5.2f, 8.4f), Offset(7f, 10.2f), 2f)
            line(c, Offset(18.8f, 8.4f), Offset(17f, 10.2f), 2f)
            line(c, Offset(8.5f, 19.5f), Offset(15.5f, 19.5f), 2f)
        }

        Glyph.Wind -> {
            val top = Path().apply {
                moveTo(3f, 9.5f)
                lineTo(13f, 9.5f)
                quadraticBezierTo(17.8f, 9.5f, 17.8f, 6.4f)
                quadraticBezierTo(17.8f, 4f, 15.4f, 4f)
            }
            val bottom = Path().apply {
                moveTo(3f, 14.5f)
                lineTo(17.5f, 14.5f)
                quadraticBezierTo(21.4f, 14.5f, 21.4f, 17.2f)
                quadraticBezierTo(21.4f, 19.8f, 18.8f, 19.8f)
            }
            drawPath(top, c, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(bottom, c, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        Glyph.Droplet -> {
            val drop = Path().apply {
                moveTo(12f, 3.6f)
                cubicTo(12f, 3.6f, 5.6f, 10.4f, 5.6f, 15f)
                cubicTo(5.6f, 18.5f, 8.5f, 21f, 12f, 21f)
                cubicTo(15.5f, 21f, 18.4f, 18.5f, 18.4f, 15f)
                cubicTo(18.4f, 10.4f, 12f, 3.6f, 12f, 3.6f)
                close()
            }
            roundedFill(drop, c, 1.2f)
        }

        Glyph.Rain -> {
            // Cloud outline (three lobes and a flat base) with three short raindrops under it.
            arc(c, Offset(7.2f, 12.4f), 3.1f, 90f, 180f, 1.9f)
            arc(c, Offset(12.2f, 10f), 4.6f, 180f, 180f, 1.9f)
            arc(c, Offset(16.8f, 12.6f), 2.9f, 270f, 180f, 1.9f)
            line(c, Offset(7.2f, 15.5f), Offset(16.8f, 15.5f), 1.9f)
            line(c, Offset(8.6f, 18.4f), Offset(7.7f, 21f), 1.9f)
            line(c, Offset(12.6f, 18.4f), Offset(11.7f, 21f), 1.9f)
            line(c, Offset(16.4f, 18.4f), Offset(15.5f, 21f), 1.9f)
        }

        Glyph.Aqi -> for (x in listOf(6f, 12f, 18f)) for ((row, y) in listOf(6f, 12f, 18f).withIndex()) {
            drawCircle(c.copy(alpha = 1f - row * 0.28f), 1.7f, Offset(x, y))
        }

        // Forward turns clockwise (arrowhead at the top pointing right), back turns the other way.
        Glyph.Forward -> skipArrow(c, mirrored = true)
        Glyph.Back -> skipArrow(c, mirrored = false)

        Glyph.Car -> {
            // Side-on hatchback: a rounded cabin on a long body, two wheels cut out of the body line.
            val cabin = Path().apply {
                moveTo(6.4f, 11f)
                lineTo(8.6f, 6.6f)
                quadraticBezierTo(9.1f, 5.8f, 10.1f, 5.8f)
                lineTo(15.2f, 5.8f)
                quadraticBezierTo(16.1f, 5.8f, 16.7f, 6.5f)
                lineTo(19.6f, 11f)
            }
            drawPath(cabin, c, style = Stroke(1.9f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            drawRoundRect(c, Offset(2.6f, 10.6f), Size(18.8f, 6f), CornerRadius(2.4f), style = Stroke(1.9f))
            drawCircle(c, 2.3f, Offset(7.4f, 17.4f))
            drawCircle(c, 2.3f, Offset(16.6f, 17.4f))
        }

        Glyph.Tuk -> {
            // Side-on three-wheeler, facing right: one outline running from the flat rear, over the canopy roof,
            // down the forward-sloping windscreen to a rounded nose. The open passenger side is cut out of it,
            // with a big rear wheel and one small front wheel.
            val shell = Path().apply {
                moveTo(3.4f, 15.4f)
                lineTo(3.4f, 6.4f)
                quadraticBezierTo(3.4f, 4.4f, 5.4f, 4.4f)
                lineTo(13.6f, 4.4f)
                quadraticBezierTo(15f, 4.4f, 15.8f, 5.6f)
                lineTo(19.6f, 11.2f)
                quadraticBezierTo(21f, 13.4f, 19.6f, 15.4f)
                close()
            }
            drawPath(shell, c, style = Stroke(1.9f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            // The open side: a doorway from the roof down to the floor line.
            drawRoundRect(c, Offset(6.4f, 6.8f), Size(5.4f, 5f), CornerRadius(1.4f))
            drawCircle(c, 2.6f, Offset(7.4f, 17.6f))
            drawCircle(c, 1.9f, Offset(17.4f, 17.8f))
        }

        Glyph.Bike -> {
            // Side-on motorbike, facing right: two wheels, a solid tank-and-seat body between them, the engine
            // block under it, and the fork rising to the handlebars.
            drawCircle(c, 3.5f, Offset(5.6f, 16.6f), style = Stroke(2f))
            drawCircle(c, 3.5f, Offset(18.4f, 16.6f), style = Stroke(2f))
            roundedFill(poly(4.6f to 10.6f, 15.6f to 9.4f, 14.2f to 13.2f, 8.4f to 13.2f), c, 1.8f)
            drawRoundRect(c, Offset(9f, 13f), Size(4.6f, 3.6f), CornerRadius(1.2f))
            line(c, Offset(5.6f, 16.6f), Offset(8.4f, 12.6f), 1.9f)
            line(c, Offset(18.4f, 16.6f), Offset(15.6f, 6.6f), 1.9f)
            line(c, Offset(13.8f, 6.4f), Offset(17.6f, 6.4f), 2f)
        }

        Glyph.Refresh -> {
            // A circle open at the top right, with its arrowhead pointing round the circle.
            arc(c, Offset(12f, 12.4f), 7.4f, -60f, 300f, 2.2f)
            roundedFill(poly(15.6f to 3.4f, 20.4f to 6.6f, 15.2f to 8.8f), c, 1.4f)
        }
        Glyph.Location -> {
            // The location arrow, already pointing up and to the right.
            roundedFill(poly(20f to 4f, 13.4f to 19.6f, 11.1f to 12.9f, 4.4f to 10.6f), c, 1.8f)
        }

        Glyph.Earbuds -> {
            // Two earbuds: a round head and a short stem each, the left one mirrored.
            drawCircle(c, 3.7f, Offset(7.4f, 8.2f))
            drawCircle(c, 3.7f, Offset(16.6f, 8.2f))
            line(c, Offset(5.5f, 11f), Offset(5.5f, 19f), 2.8f)
            line(c, Offset(18.5f, 11f), Offset(18.5f, 19f), 2.8f)
        }

        Glyph.Check -> {
            val tick = Path().apply {
                moveTo(5f, 12.8f)
                lineTo(9.6f, 17.4f)
                lineTo(19f, 7f)
            }
            drawPath(tick, c, style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.chevron(c: Color, up: Boolean) {
    val path = Path().apply {
        if (up) {
            moveTo(5.5f, 15f)
            lineTo(12f, 8.5f)
            lineTo(18.5f, 15f)
        } else {
            moveTo(5.5f, 9f)
            lineTo(12f, 15.5f)
            lineTo(18.5f, 9f)
        }
    }
    drawPath(path, c, style = Stroke(2.8f, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

private fun DrawScope.sideChevron(c: Color, left: Boolean) {
    val path = Path().apply {
        if (left) {
            moveTo(15f, 5.5f)
            lineTo(8.5f, 12f)
            lineTo(15f, 18.5f)
        } else {
            moveTo(9f, 5.5f)
            lineTo(15.5f, 12f)
            lineTo(9f, 18.5f)
        }
    }
    drawPath(path, c, style = Stroke(2.8f, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

/** Lock shackle: a half circle with two legs, ending on top of the lock body. */
private fun DrawScope.shackle(c: Color) {
    arc(c, Offset(12f, 8f), 3.8f, 180f, 180f, 2.1f)
    line(c, Offset(8.2f, 8f), Offset(8.2f, 10.8f), 2.1f)
    line(c, Offset(15.8f, 8f), Offset(15.8f, 10.8f), 2.1f)
}

/** Circular arrow used by skip back / forward (the number is drawn on top as text). */
private fun DrawScope.skipArrow(c: Color, mirrored: Boolean) {
    withTransform({ if (mirrored) scale(-1f, 1f, pivot = Offset(12f, 12f)) }) {
        val centre = Offset(12f, 13f)
        val r = 8.4f
        val start = -75f
        val sweep = 290f
        arc(c, centre, r, start, sweep, 2.1f)

        // Arrowhead at the end of the arc, pointing along the direction of travel (clockwise).
        val end = Math.toRadians((start + sweep).toDouble())
        val p = Offset(centre.x + r * cos(end).toFloat(), centre.y + r * sin(end).toFloat())
        val t = Offset(-sin(end).toFloat(), cos(end).toFloat())
        val n = Offset(cos(end).toFloat(), sin(end).toFloat())
        val tip = p + t * 3.6f
        val b1 = p - t * 0.6f + n * 3.1f
        val b2 = p - t * 0.6f - n * 3.1f
        roundedFill(poly(tip.x to tip.y, b1.x to b1.y, b2.x to b2.y), c, 1.2f)
    }
}
