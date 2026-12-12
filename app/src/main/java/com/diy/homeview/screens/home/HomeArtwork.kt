package com.diy.homeview.screens.home

import android.graphics.BlurMaskFilter
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The five Home Modular themes: amber waves, teal tiles, purple folds, silver ribbons and graphite (dark) ribbons. */
val HomeThemeNames = listOf("Amber", "Teal", "Purple", "Silver", "Graphite")

/**
 * Our own procedural artwork (drawn in code, nothing copied), lit from the top left so it has depth for
 * the glass to bend: 0 amber = warm waves with bright crests, 1 teal = faceted tiles under big lit palm leaves,
 * 2 purple = lit folded facets, 3 silver = light grey ribbons with a soft shadow and a specular edge, 4 graphite =
 * the same ribbons in dark grey on near-black.
 */
@Composable
fun HomeArtwork(theme: Int, modifier: Modifier = Modifier) {
    // clipToBounds: the artwork deliberately starts a little outside the screen so there are no gaps at the edges.
    // Without clipping, that overflow shows up on the neighbouring face while swiping between faces.
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        // The scene is drawn into a bitmap once and reused: redrawing its soft shadows and gradients every time a face is
        // built cost about 100 ms on the phone (the hitch when going back to the Home face).
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w > 0 && h > 0) {
            val bitmap = ArtworkCache.get(theme, w, h) {
                val bmp = ImageBitmap(w, h)
                CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), Size(w.toFloat(), h.toFloat())) { drawScene(theme) }
                bmp
            }
            drawImage(bitmap)
        }
    }
}

/** Renders each theme at most once per screen size. Only the last two are kept (a full-screen bitmap is about 18 MB). */
private object ArtworkCache {
    private val map = LinkedHashMap<Triple<Int, Int, Int>, ImageBitmap>()

    @Synchronized
    fun get(theme: Int, w: Int, h: Int, render: () -> ImageBitmap): ImageBitmap {
        val key = Triple(theme, w, h)
        map[key]?.let { return it }
        val bmp = render()
        map[key] = bmp
        while (map.size > 2) map.remove(map.keys.first())
        return bmp
    }
}

private fun DrawScope.drawScene(theme: Int) {
    when (theme) {
        0 -> amberWaves()
        1 -> tealTiles()
        2 -> purpleFolds()
        3 -> silverRibbons()
        else -> graphiteRibbons()
    }
    depthFinish(light = theme == 3)
}

/** Deterministic pseudo-random number 0..1 for a grid cell, so the artwork never changes between frames. */
private fun hash(i: Int, j: Int, salt: Int = 0): Float {
    var x = i * 374761393 + j * 668265263 + salt * 2147483647
    x = (x xor (x shr 13)) * 1274126177
    return ((x xor (x shr 16)) and 0xFFFF) / 65535f
}

/** A soft dark shadow of [path], moved by ([dx], [dy]) and blurred by [blurPx]. One blur per call, so keep calls few. */
private fun DrawScope.softShadow(path: Path, dx: Float, dy: Float, blurPx: Float, alpha: Float) {
    val paint = Paint().apply {
        color = Color.Black.copy(alpha = alpha)
        asFrameworkPaint().maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
    }
    translate(left = dx, top = dy) { drawIntoCanvas { it.drawPath(path, paint) } }
}

/** Light from the top left and a soft vignette in the corners, so every theme reads as lit and slightly curved. */
private fun DrawScope.depthFinish(light: Boolean) {
    val reach = hypot(size.width, size.height)
    drawRect(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = if (light) 0.22f else 0.14f), Color.Transparent),
            center = Offset(size.width * 0.2f, size.height * 0.1f),
            radius = reach * 0.55f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = if (light) 0.08f else 0.20f)),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = reach * 0.62f,
        ),
    )
}

// ---------------------------------------------------------------------------------------------------------------
// Amber

private fun DrawScope.amberWaves() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFB347), Color(0xFFE2570F), Color(0xFF7D2008))))
    val bands = 9
    for (b in 0 until bands) {
        val y = size.height * (0.08f + b * 0.11f)
        val amp = size.height * (0.05f + 0.012f * b)
        val phase = b * 0.9f
        val crest = Path()
        var x = 0f
        var first = true
        while (x <= size.width + 24f) {
            val t = x / size.width * 2f * PI.toFloat() * 1.3f + phase
            val yy = y + amp * sin(t) + amp * 0.4f * sin(t * 2.1f + b)
            if (first) { crest.moveTo(x, yy); first = false } else crest.lineTo(x, yy)
            x += 24f
        }
        val body = Path().apply {
            addPath(crest)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        // Each wave throws a soft shadow upward onto the one behind it, then is filled darker toward its base...
        softShadow(body, dx = 0f, dy = -amp * 0.35f, blurPx = amp * 0.7f, alpha = 0.22f)
        drawPath(
            body,
            Brush.verticalGradient(
                listOf(Color(0x40FFE2B0), Color(0x14FFB070), Color(0x337D2008)),
                startY = y - amp, endY = y + size.height * 0.25f,
            ),
        )
        // ...and has a bright edge where the light catches its crest.
        drawPath(crest, Color(0x66FFE9C4), style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Teal

private fun DrawScope.tealTiles() {
    drawRect(Brush.linearGradient(listOf(Color(0xFF0B6B5F), Color(0xFF0F8F7E))))
    val palette = listOf(Color(0xFF0F8F7E), Color(0xFF14A590), Color(0xFF0A5A50), Color(0xFF1BB5A0), Color(0xFF0D7A6C))
    val tile = 150.dp.toPx()
    val cols = (size.width / tile).toInt() + 3
    val rows = (size.height / tile).toInt() + 3
    for (j in -1 until rows) for (i in -1 until cols) {
        // Faceted diamond tiles on a staggered grid: each is lit from the top left, with a bright edge on the lit sides.
        val cx = i * tile + if (j % 2 == 0) 0f else tile / 2f
        val cy = j * tile / 2f
        val base = palette[(hash(i, j) * palette.size).toInt().coerceAtMost(palette.lastIndex)]
        val alpha = 0.55f + 0.4f * hash(i, j, 7)
        val half = tile / 2f * 0.96f
        val path = Path().apply {
            moveTo(cx, cy - half)
            lineTo(cx + half, cy)
            lineTo(cx, cy + half)
            lineTo(cx - half, cy)
            close()
        }
        drawPath(
            path,
            Brush.linearGradient(
                listOf(lerp(base, Color.White, 0.18f), base, lerp(base, Color.Black, 0.22f)),
                start = Offset(cx - half, cy - half), end = Offset(cx + half, cy + half),
            ),
            alpha = alpha,
        )
        val lit = Path().apply { moveTo(cx, cy + half); lineTo(cx - half, cy); lineTo(cx, cy - half) }
        drawPath(lit, Color.White.copy(alpha = 0.10f), style = Stroke(width = 1.5.dp.toPx()))
    }
    // Big palm leaves over the tiles, each throwing a soft shadow, for a 3D look.
    val h = size.height
    fanLeaf(Offset(size.width * 0.10f, h * 0.30f), h * 0.46f, rotation = 0.2f)
    fanLeaf(Offset(size.width * 0.66f, h * 0.92f), h * 0.52f, rotation = 0.9f)
    fanLeaf(Offset(size.width * 0.96f, h * 0.10f), h * 0.36f, rotation = 1.6f)
}

/** A fan palm leaf: [petals] teardrop blades around a centre, lit from the top left, with one soft shadow for all. */
private fun DrawScope.fanLeaf(center: Offset, radius: Float, rotation: Float, petals: Int = 14) {
    val all = Path()
    val blades = ArrayList<Pair<Path, Offset>>()
    for (k in 0 until petals) {
        val a = rotation + k * (2f * PI.toFloat() / petals)
        val dir = Offset(cos(a), sin(a))
        val perp = Offset(-dir.y, dir.x)
        val len = radius * (0.88f + 0.12f * hash(k, petals, 11))
        val w = radius * 0.17f
        val tip = center + dir * len
        val blade = Path().apply {
            moveTo(center.x, center.y)
            quadraticTo(center.x + dir.x * len * 0.55f + perp.x * w, center.y + dir.y * len * 0.55f + perp.y * w, tip.x, tip.y)
            quadraticTo(center.x + dir.x * len * 0.55f - perp.x * w, center.y + dir.y * len * 0.55f - perp.y * w, center.x, center.y)
            close()
        }
        all.addPath(blade)
        blades += blade to tip
    }
    softShadow(all, dx = radius * 0.05f, dy = radius * 0.09f, blurPx = radius * 0.10f, alpha = 0.32f)
    for ((k, pair) in blades.withIndex()) {
        val (blade, tip) = pair
        // Blades facing the light (upper left) are brighter, the others darker; each is dark at the base, lighter at the tip.
        val a = rotation + k * (2f * PI.toFloat() / petals)
        val facing = (-cos(a) - sin(a)) * 0.5f // -1..1, positive when the blade points up and to the left
        val tipColor = lerp(Color(0xFF1FC0AA), if (facing > 0) Color.White else Color(0xFF0A5A50), kotlin.math.abs(facing) * 0.35f)
        drawPath(blade, Brush.linearGradient(listOf(Color(0xFF0A5A50), tipColor), start = center, end = tip), alpha = 0.92f)
        // The midrib.
        drawLine(Color.Black.copy(alpha = 0.18f), center, center + (tip - center) * 0.92f, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawPath(blade, Color.White.copy(alpha = 0.10f), style = Stroke(width = 1.dp.toPx()))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Purple

private fun DrawScope.purpleFolds() {
    drawRect(Brush.linearGradient(listOf(Color(0xFF3B1F8F), Color(0xFF8E5BFF)), start = Offset.Zero, end = Offset(size.width, size.height)))
    val palette = listOf(Color(0xFF5B34D6), Color(0xFF7A4BFF), Color(0xFF3F2299), Color(0xFFA27CFF), Color(0xFF6A3FE8))
    val cols = 9
    val rows = 6
    val cw = size.width / (cols - 1)
    val ch = size.height / (rows - 1)
    // Jittered grid of points, split into triangles, each a differently lit fold.
    fun point(i: Int, j: Int): Offset {
        val jx = (hash(i, j, 1) - 0.5f) * cw * 0.7f
        val jy = (hash(i, j, 2) - 0.5f) * ch * 0.7f
        return Offset(i * cw + jx, j * ch + jy)
    }
    fun fold(a: Offset, b: Offset, c: Offset, i: Int, j: Int, salt: Int) {
        val path = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() }
        val base = palette[(hash(i, j, salt) * palette.size).toInt().coerceAtMost(4)]
        // A fold tilted toward the top left catches the light; one tilted away falls into shade.
        val shade = hash(i, j, salt + 1) - 0.5f
        val lit = lerp(base, if (shade > 0) Color.White else Color.Black, kotlin.math.abs(shade) * 0.45f)
        val centre = Offset((a.x + b.x + c.x) / 3f, (a.y + b.y + c.y) / 3f)
        drawPath(
            path,
            Brush.linearGradient(listOf(lerp(lit, Color.White, 0.10f), lit, lerp(lit, Color.Black, 0.18f)), start = a, end = Offset(centre.x * 2 - a.x, centre.y * 2 - a.y)),
            alpha = 0.55f + 0.35f * hash(i, j, salt + 2),
        )
        drawPath(path, Color.White.copy(alpha = 0.07f), style = Stroke(width = 1.dp.toPx()))
    }
    for (j in 0 until rows - 1) for (i in 0 until cols - 1) {
        val a = point(i, j)
        val b = point(i + 1, j)
        val c = point(i, j + 1)
        val d = point(i + 1, j + 1)
        fold(a, b, c, i, j, 3)
        fold(b, d, c, i, j, 5)
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Silver

private fun DrawScope.silverRibbons() {
    // Neutral light greys only: no pink, blue or lilac in the ribbons.
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF5F5F6), Color(0xFFC4C4C8))))
    val tints = listOf(Color(0x99FFFFFF), Color(0x66D9D9DD), Color(0x66CBCBD0), Color(0x88FFFFFF), Color(0x55DEDEE2))
    ribbons(tints, shadowAlpha = 0.16f, edgeAlpha = 0.85f, bodyEdge = Color(0xAAFFFFFF))
}

/** The ribbons both grey themes share: [tints] cycle through the seven ribbons. */
private fun DrawScope.ribbons(tints: List<Color>, shadowAlpha: Float, edgeAlpha: Float, bodyEdge: Color) {
    for (r in 0 until 7) {
        val y = size.height * (0.1f + r * 0.14f)
        val lift = size.height * (0.18f + 0.03f * r)
        val thick = size.height * (0.07f + 0.012f * (r % 3))
        val path = Path().apply {
            moveTo(-60f, y)
            cubicTo(size.width * 0.30f, y - lift, size.width * 0.62f, y + lift, size.width + 60f, y - lift * 0.4f)
            lineTo(size.width + 60f, y - lift * 0.4f + thick)
            cubicTo(size.width * 0.62f, y + lift + thick, size.width * 0.30f, y - lift + thick, -60f, y + thick)
            close()
        }
        // A soft shadow under each ribbon makes it float above the next one.
        softShadow(path, dx = 0f, dy = thick * 0.55f, blurPx = thick * 0.6f, alpha = shadowAlpha)
        drawPath(
            path,
            Brush.horizontalGradient(listOf(Color.Transparent, tints[r % tints.size], bodyEdge, Color.Transparent)),
        )
        // Specular edge along the top of the ribbon.
        val edge = Path().apply {
            moveTo(-60f, y)
            cubicTo(size.width * 0.30f, y - lift, size.width * 0.62f, y + lift, size.width + 60f, y - lift * 0.4f)
        }
        drawPath(edge, Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = edgeAlpha), Color.Transparent)), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Graphite: the dark one

private fun DrawScope.graphiteRibbons() {
    // Near-black, so most pixels are (almost) off on an OLED; the ribbons are soft greys and an edge of light.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF111113), Color(0xFF020203))))
    val tints = listOf(Color(0x40FFFFFF), Color(0x33C4C4C8), Color(0x2EAEAEB4), Color(0x38FFFFFF), Color(0x26BEBEC4))
    ribbons(tints, shadowAlpha = 0.45f, edgeAlpha = 0.30f, bodyEdge = Color(0x55FFFFFF))
}
