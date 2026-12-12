package com.diy.homeview.screens.weather

import com.diy.homeview.ui.theme.HvMotion
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.diy.homeview.data.weather.WeatherCondition

/**
 * Full-screen animated sky that matches the weather. Android 13+ with effects on: [ShaderSky], real-looking clouds
 * from a shader. Otherwise (older devices, lite mode): [DrawnSky], soft puffs drawn from one picture.
 */
@Composable
fun WeatherSky(condition: WeatherCondition, isDay: Boolean, modifier: Modifier = Modifier) {
    val lite = !com.diy.homeview.dev.LocalAppSettings.current.blurEnabled
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !lite) {
        ShaderSky(condition, isDay, modifier)
    } else {
        DrawnSky(condition, isDay, modifier)
    }
}

/**
 * The fallback sky: clear (sun glow or stars), partly cloudy, cloudy (thick grey clouds) and rain (falling streaks).
 * Clouds drift slowly and rain falls. Our own drawing.
 */
@Composable
private fun DrawnSky(condition: WeatherCondition, isDay: Boolean, modifier: Modifier = Modifier) {
    val puff = remember { cloudPuff() }
    val transition = rememberInfiniteTransition(label = "sky")
    // 0..1 over two minutes for the clouds, over 1.1 seconds for the rain.
    val drift by transition.animateFloat(0f, 1f, HvMotion.linearLoop(HvMotion.skyDriftMillis), label = "drift")
    val fall by transition.animateFloat(0f, 1f, HvMotion.linearLoop(HvMotion.rainFallMillis), label = "fall")

    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val (top, bottom) = skyColors(condition, isDay)
        drawRect(Brush.verticalGradient(listOf(top, bottom)))

        if (condition == WeatherCondition.Sunny) {
            if (isDay) sunGlow() else stars()
        }
        if (condition == WeatherCondition.PartlyCloudy) {
            if (isDay) sunGlow(alpha = 0.55f) else stars(alpha = 0.6f)
            clouds(drift, puff, count = 5, tint = if (isDay) SkyArt.partlyCloudDay else SkyArt.partlyCloudNight)
        }
        if (condition == WeatherCondition.Cloudy) {
            clouds(drift, puff, count = 9, tint = if (isDay) SkyArt.cloudDay else SkyArt.cloudNight)
        }
        if (condition == WeatherCondition.Rain) {
            clouds(drift, puff, count = 9, tint = if (isDay) SkyArt.rainCloudDay else SkyArt.rainCloudNight)
            rain(fall)
        }
    }
}

/** The sky's palette: art, not UI colour (docs/DESIGN.md §2 lets the weather sky keep raw values). */
private object SkyArt {
    // Sky gradients, top to bottom.
    val clearNightTop = Color(0xFF0B1330)
    val clearNightBottom = Color(0xFF2A4175)
    val overcastNightTop = Color(0xFF151C2E)
    val overcastNightBottom = Color(0xFF3A4660)
    val sunnyTop = Color(0xFF1B6FD6)
    val sunnyBottom = Color(0xFF6EC1F7)
    val partlyCloudyTop = Color(0xFF1F73DE)
    val partlyCloudyBottom = Color(0xFF5FB6F2)
    val cloudyTop = Color(0xFF4BAFCF)
    val cloudyBottom = Color(0xFF9ED5E6)
    val rainTop = Color(0xFF3A4A63)
    val rainBottom = Color(0xFF6C7D96)

    // Cloud tints.
    val partlyCloudDay = Color(0xCCFFFFFF)
    val partlyCloudNight = Color(0x66B8C4E0)
    val cloudDay = Color(0xDDE9EEF4)
    val cloudNight = Color(0x889AA6C0)
    val rainCloudDay = Color(0xDDB9C3CF)
    val rainCloudNight = Color(0x88707C94)

    // Sun glow (inner, outer) and rain streaks.
    val sunCore = Color(0xFFFFF4C8)
    val sunHaze = Color(0xFFFFE08A)
    val rainStreak = Color(0x55DCE8F5)
}

internal fun skyColors(condition: WeatherCondition, isDay: Boolean): Pair<Color, Color> = when {
    !isDay -> when (condition) {
        WeatherCondition.Sunny, WeatherCondition.PartlyCloudy -> SkyArt.clearNightTop to SkyArt.clearNightBottom
        else -> SkyArt.overcastNightTop to SkyArt.overcastNightBottom
    }
    // Vivid blues: clear and partly cloudy are deep blue fading to light blue, mostly cloudy is
    // a cool turquoise, rain is a dark slate blue.
    condition == WeatherCondition.Sunny -> SkyArt.sunnyTop to SkyArt.sunnyBottom
    condition == WeatherCondition.PartlyCloudy -> SkyArt.partlyCloudyTop to SkyArt.partlyCloudyBottom
    condition == WeatherCondition.Cloudy -> SkyArt.cloudyTop to SkyArt.cloudyBottom
    else -> SkyArt.rainTop to SkyArt.rainBottom
}

/** Size unit for the sun and clouds: the width, but never more than 1.6 x the height, so they don't swell on a wide phone. */
private val DrawScope.skyUnit: Float get() = minOf(size.width, size.height * 1.6f)

private fun DrawScope.sunGlow(alpha: Float = 1f) {
    val c = Offset(size.width * 0.82f, size.height * 0.16f)
    drawCircle(
        Brush.radialGradient(
            listOf(SkyArt.sunCore.copy(alpha = 0.95f * alpha), SkyArt.sunHaze.copy(alpha = 0.35f * alpha), Color.Transparent),
            center = c,
            radius = skyUnit * 0.38f,
        ),
        radius = skyUnit * 0.38f,
        center = c,
    )
}

private fun DrawScope.stars(alpha: Float = 1f) {
    for (i in 0 until 70) {
        val x = size.width * frac(i * 0.61803f + 0.13f)
        val y = size.height * 0.75f * frac(i * 0.37f + 0.29f)
        val r = (1.2f + 2.4f * frac(i * 0.83f)) * 1.dp.toPx()
        drawCircle(Color.White.copy(alpha = (0.35f + 0.5f * frac(i * 0.57f)) * alpha), r, Offset(x, y))
    }
}

/** One soft white puff (opaque in the middle, fading to nothing), 256 x 256 px, made once and reused for every puff. */
private fun cloudPuff(): ImageBitmap {
    val size = 256
    val bitmap = ImageBitmap(size, size)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
    val paint = Paint().apply {
        shader = RadialGradientShader(
            center = Offset(size / 2f, size / 2f),
            radius = size / 2f,
            colors = listOf(Color.White, Color.White.copy(alpha = 0.55f), Color.Transparent),
        )
    }
    canvas.drawCircle(Offset(size / 2f, size / 2f), size / 2f, paint)
    return bitmap
}

/**
 * A cloud is a cluster of soft puffs (each a radial fade, so there are no hard edges). They drift right and wrap
 * around the screen.
 */
private fun DrawScope.clouds(drift: Float, puff: ImageBitmap, count: Int, tint: Color) {
    for (i in 0 until count) {
        val scale = 0.7f + 0.9f * frac(i * 0.71f)
        val cw = skyUnit * 0.22f * scale
        val speed = 0.6f + 0.8f * frac(i * 0.43f)
        val travel = size.width + cw * 2f
        val x = ((frac(i * 0.47f) * travel + drift * travel * speed * 2f) % travel) - cw
        val y = size.height * (0.05f + 0.5f * frac(i * 0.29f + 0.1f))
        val puffs = listOf(
            Offset(0.18f, 0.55f) to 0.30f,
            Offset(0.42f, 0.38f) to 0.40f,
            Offset(0.66f, 0.52f) to 0.34f,
            Offset(0.86f, 0.62f) to 0.24f,
            Offset(0.40f, 0.66f) to 0.34f,
        )
        for ((p, r) in puffs) {
            val c = Offset(x + cw * p.x, y + cw * 0.5f * p.y * 2f * 0.5f + cw * 0.25f)
            val radius = cw * r
            // The puff is one shared white radial picture, drawn at this size and tinted: no gradient is rebuilt per frame.
            val scale = 2f * radius / puff.width
            withTransform({
                translate(c.x - radius, c.y - radius)
                scale(scale, scale, pivot = Offset.Zero)
            }) { drawImage(puff, colorFilter = ColorFilter.tint(tint)) }
        }
    }
}

internal fun DrawScope.rain(fall: Float) {
    val length = 38.dp.toPx()
    for (i in 0 until 90) {
        val x = size.width * frac(i * 0.61803f)
        val speed = 0.8f + 0.5f * frac(i * 0.37f)
        val y = ((frac(i * 0.27f) + fall * speed) % 1f) * (size.height + length) - length
        drawLine(
            SkyArt.rainStreak,
            Offset(x, y),
            Offset(x - length * 0.12f, y + length),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Fractional part, used to scatter things pseudo-randomly but the same on every frame. */
private fun frac(v: Float): Float = v - kotlin.math.floor(v)
