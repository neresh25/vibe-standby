package com.diy.homeview.screens.weather

import android.graphics.RuntimeShader
import com.diy.homeview.ui.theme.HvMotion
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.diy.homeview.data.weather.WeatherCondition

/**
 * Clouds from a shader: domain-warped fractal noise for the shape, a second sample nudged toward the sun for the
 * light (lit tops, shaded bellies, a bright rim near the sun), a sky gradient, a sun glow, and stars at night.
 * The clouds roll and drift slowly. Our own code, no pictures.
 * The float3 colours inside the shader (cloud light and shade, sun tint) are art, not UI colour, so they stay raw
 * (docs/DESIGN.md §2); the sky gradient itself comes from skyColors() in WeatherSky.kt.
 */
private const val SKY_SHADER = """
uniform float2 res;
uniform float time;
uniform float4 top;
uniform float4 bottom;
uniform float cover;
uniform float shade;
uniform float night;
uniform float sun;
uniform float2 sunPos;

float hash(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
               mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 6; i++) {
        v += a * noise(p);
        p = p * 2.03 + float2(17.1, 9.2);
        a *= 0.5;
    }
    return v;
}

half4 main(float2 fc) {
    float2 uv = fc / res;
    float aspect = res.x / res.y;
    float2 at = float2(uv.x * aspect, uv.y);

    // Sky, a little deeper at the top.
    float3 sky = mix(top.rgb, bottom.rgb, smoothstep(0.0, 1.0, uv.y));

    // Sun glow: a wide haze and a hot core.
    float2 sp = float2(sunPos.x * aspect, sunPos.y);
    float ds = length(at - sp);
    sky += float3(1.0, 0.92, 0.72) * sun * (0.45 * exp(-ds * 5.0) + 0.85 * exp(-ds * 30.0));

    // Stars at night, twinkling, fewer toward the horizon.
    float2 cell = floor(fc / 3.0);
    float h = hash(cell);
    float twinkle = 0.55 + 0.45 * sin(time * 1.7 + h * 60.0);
    sky += float3(step(0.9972, h) * night * twinkle * (1.0 - uv.y));

    // Cloud shape: warped noise, drifting right and slowly changing.
    float t = time;
    // A gentle warp only: strong warping makes marble swirls, not clouds. Squashed vertically so clouds are wider
    // than tall, and the low octaves dominate, so they read as soft heaps.
    float2 p = float2(at.x * 1.5, at.y * 2.3) + float2(-t * 0.016, 0.0);
    float2 q = float2(fbm(p * 0.7 + float2(0.0, t * 0.01)), fbm(p * 0.7 + float2(5.2, 1.3) - t * 0.008));
    float2 w = p + 0.55 * q;
    float n = fbm(w);
    // Billows: a bit of extra puff where the large-scale shape is already dense.
    n += 0.12 * (1.0 - abs(2.0 * noise(w * 3.1 + t * 0.02) - 1.0)) * smoothstep(0.35, 0.7, n);

    // Fewer clouds low on the horizon of a clear sky, more up top.
    float thresh = mix(0.74, 0.28, cover) + (uv.y - 0.4) * 0.10 * (1.0 - cover);
    float d = smoothstep(thresh, thresh + 0.22, n);

    // Light: compare with a sample nudged toward the sun. Where density falls toward the sun the cloud is lit.
    float2 toSun = normalize(sp - at + float2(0.0001, 0.0001)) * 0.09;
    float n2 = fbm(w + toSun);
    float lit = clamp(0.58 + (n - n2) * 5.0, 0.0, 1.0);

    float3 litCol = mix(float3(1.0, 0.995, 0.98), float3(0.78, 0.82, 0.88), shade);
    float3 darkCol = mix(float3(0.70, 0.76, 0.86), float3(0.30, 0.34, 0.42), shade);
    litCol = mix(litCol, float3(0.40, 0.45, 0.58), night);
    darkCol = mix(darkCol, float3(0.10, 0.13, 0.20), night);
    float3 cloud = mix(darkCol, litCol, lit);

    // Thick parts are darker underneath; thin edges glow when the sun is behind them.
    cloud *= 1.0 - 0.18 * smoothstep(0.5, 1.0, d) * (1.0 - lit);
    cloud += float3(1.0, 0.94, 0.80) * sun * exp(-ds * 4.0) * (1.0 - d) * 0.9;

    float3 col = mix(sky, cloud, d * 0.97);
    return half4(half3(col), 1.0);
}
"""

/** How finely the shader is drawn: 1 / [DOWNSCALE] of the screen, then stretched. Clouds are soft, so it can't be seen. */
private const val DOWNSCALE = 4

private class SkyLook(val cover: Float, val shade: Float, val sun: Float)

private fun lookFor(condition: WeatherCondition, isDay: Boolean): SkyLook = when (condition) {
    WeatherCondition.Sunny -> SkyLook(cover = 0.30f, shade = 0f, sun = if (isDay) 1f else 0f)
    WeatherCondition.PartlyCloudy -> SkyLook(cover = 0.70f, shade = 0.06f, sun = if (isDay) 0.85f else 0f)
    WeatherCondition.Cloudy -> SkyLook(cover = 0.92f, shade = 0.38f, sun = if (isDay) 0.25f else 0f)
    WeatherCondition.Rain -> SkyLook(cover = 1.0f, shade = 0.85f, sun = 0f)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun ShaderSky(condition: WeatherCondition, isDay: Boolean, modifier: Modifier = Modifier) {
    val shader = remember { RuntimeShader(SKY_SHADER) }
    val brush = remember(shader) { ShaderBrush(shader) }
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // The clouds drift slowly, so 24 updates a second look the same as 120 and cost a fifth of the drawing
        // (measured: the sky used 83 % of a CPU core at 120 fps on the S23).
        val start = withFrameNanos { it }
        var last = start
        while (true) {
            withFrameNanos { now ->
                if (now - last >= 41_000_000L) {
                    last = now
                    seconds = (now - start) / 1_000_000_000f
                }
            }
        }
    }
    val look = lookFor(condition, isDay)
    val (top, bottom) = skyColors(condition, isDay)

    Box(modifier.fillMaxSize().clipToBounds()) {
        // Drawn small into its own layer, then the layer is stretched to the full size.
        Canvas(
            Modifier
                .layout { measurable, constraints ->
                    val w = constraints.maxWidth / DOWNSCALE
                    val h = constraints.maxHeight / DOWNSCALE
                    val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    scaleX = DOWNSCALE.toFloat()
                    scaleY = DOWNSCALE.toFloat()
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            shader.setFloatUniform("res", size.width, size.height)
            shader.setFloatUniform("time", seconds)
            shader.setFloatUniform("top", top.red, top.green, top.blue, 1f)
            shader.setFloatUniform("bottom", bottom.red, bottom.green, bottom.blue, 1f)
            shader.setFloatUniform("cover", look.cover)
            shader.setFloatUniform("shade", look.shade)
            shader.setFloatUniform("night", if (isDay) 0f else 1f)
            shader.setFloatUniform("sun", look.sun)
            shader.setFloatUniform("sunPos", 0.80f, 0.14f)
            drawRect(brush)
        }

        if (condition == WeatherCondition.Rain) {
            val transition = rememberInfiniteTransition(label = "rain")
            val fall by transition.animateFloat(
                0f, 1f, HvMotion.linearLoop(HvMotion.rainFallMillis), label = "fall",
            )
            Canvas(Modifier.fillMaxSize()) { rain(fall) }
        }
    }
}
