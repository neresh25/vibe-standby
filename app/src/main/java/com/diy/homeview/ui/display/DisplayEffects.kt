package com.diy.homeview.ui.display

import android.graphics.ColorMatrix
import com.diy.homeview.ui.theme.HvMotion
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.kit.rememberMinuteMillis
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

/**
 * Two things done once, on the root of the whole UI, so every screen gets them without being redesigned:
 *
 * - Pixel shift ([shift]): the content drifts up to 3 dp, one step a minute, along a 9-point loop, so no pixel shows
 *   the same thing for hours (OLED burn-in). Translation only, never scale: scaling would soften text (see the note
 *   in DesignCanvas). Each step glides over 3 s so it is never noticed.
 * - Night look ([night]): the picture is turned into shades of red on black, fading over 1.5 s. On Android 12+ this
 *   is a colour-matrix RenderEffect (the same kind GlassBackdrop uses); below that a red Multiply layer.
 */
@Composable
fun Modifier.displayEffects(shift: Boolean, night: Boolean): Modifier {
    val minute = rememberMinuteMillis()
    val step = ((minute() / 60_000L) % ShiftLoop.size).toInt()
    val (tx, ty) = if (shift) ShiftLoop[step] else (0f to 0f)
    val x by animateFloatAsState(tx, HvMotion.time(HvMotion.pixelShiftMillis), label = "shiftX")
    val y by animateFloatAsState(ty, HvMotion.time(HvMotion.pixelShiftMillis), label = "shiftY")
    val amount by animateFloatAsState(if (night) 1f else 0f, HvMotion.time(HvMotion.nightFadeMillis), label = "night")

    val base = this.graphicsLayer {
        translationX = x.dp.toPx()
        translationY = y.dp.toPx()
        if (amount > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            compositingStrategy = CompositingStrategy.Offscreen
            renderEffect = nightEffect(amount)
        }
    }
    return if (amount > 0f && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        base
            .drawWithContent {
                // The same colour matrix as the Android 12+ path, drawn through a layer, so the look (and the 65% cap
                // on the red) is the same on every version.
                val paint = Paint().apply { colorFilter = nightFilter(amount) }
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
                    drawContent()
                    canvas.restore()
                }
            }
    } else {
        base
    }
}

/** A square-ish loop of 9 offsets in dp, centre first, at most 3 dp from the middle. */
private val ShiftLoop = listOf(
    0f to 0f, 3f to 0f, 3f to 3f, 0f to 3f, -3f to 3f, -3f to 0f, -3f to -3f, 0f to -3f, 3f to -3f,
)

/**
 * The brightest the red gets (1 = full). Was 0.65 while light screens kept their pale wallpaper at night; the backdrop
 * now goes black at night, so 0.85 lets coloured text read without a glaring wall.
 */
private const val NightGain = 0.85f

/** Identity at 0, red = luminance (green and blue gone) at 1. Cached for the two resting values. */
private val effectCache = HashMap<Int, androidx.compose.ui.graphics.RenderEffect>()

private fun nightMatrix(a: Float) = floatArrayOf(
    lerp(1f, 0.299f * NightGain, a), lerp(0f, 0.587f * NightGain, a), lerp(0f, 0.114f * NightGain, a), 0f, 0f,
    0f, 1f - a, 0f, 0f, 0f,
    0f, 0f, 1f - a, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

private fun nightEffect(amount: Float): androidx.compose.ui.graphics.RenderEffect {
    // Quantised to 1/16 so the fade reuses a handful of effects instead of building one per frame.
    val key = (amount.coerceIn(0f, 1f) * 16f).toInt()
    return effectCache.getOrPut(key) {
        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix(nightMatrix(key / 16f)))).asComposeRenderEffect()
    }
}

private val filterCache = HashMap<Int, ColorFilter>()

/** Below Android 12: the same matrix as a colour filter, cached for the same 16 steps. */
private fun nightFilter(amount: Float): ColorFilter {
    val key = (amount.coerceIn(0f, 1f) * 16f).toInt()
    return filterCache.getOrPut(key) { ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(nightMatrix(key / 16f))) }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
