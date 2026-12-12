package com.diy.homeview.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.diy.homeview.ui.theme.HvDimens
import kotlin.math.max
import kotlin.math.min

/** Which layout set a screen should use. [Portrait] = the phone held upright (D17); Square is not built. */
enum class FormFactor { Landscape, Square, Portrait }

val LocalFormFactor = compositionLocalOf { FormFactor.Landscape }

/**
 * The real design canvas: always 800 dp tall, [width] wide (1280 on the 16:10 tablet, about 1716 on the S23 Ultra).
 * [cutout] is how deep the front camera hole reaches in from a short edge, in design dp (0 when there is none).
 */
@Immutable
data class CanvasInfo(
    val width: Dp = HvDimens.baseWidth,
    val height: Dp = HvDimens.designHeight,
    val cutout: Dp = 0.dp,
    /** Upright, room kept at the top for the timer pill while a timer runs (added by [top]). 0 otherwise. */
    val topReserve: Dp = 0.dp,
) {
    /**
     * The phone held upright: the canvas is 800 dp wide and as tall as the screen allows (about 1716 on the S23). The
     * camera hole is then at the top, so [side] ignores it and [top] keeps clear of it.
     */
    val isPortrait: Boolean get() = height > width

    /** A long phone screen held sideways: screens may switch to their wide layout. The tablet (1280) never is. */
    val isWide: Boolean get() = !isPortrait && width >= 1440.dp

    /** The extra width over the tablet's 1280. */
    val extraWidth: Dp get() = width - HvDimens.baseWidth

    /**
     * A side margin that keeps content clear of the camera hole: [margin] itself when there is no hole (the tablet,
     * so its layouts stay identical), otherwise at least the hole's depth plus 16 dp. Used on both sides, so turning
     * the phone over moves nothing.
     */
    fun side(margin: Dp): Dp = if (cutout == 0.dp || isPortrait) margin else max(margin, cutout + 16.dp)

    /** A top margin that keeps content clear of the camera hole when the phone is upright. */
    fun top(margin: Dp): Dp = topWithoutReserve(margin) + topReserve

    /** [top] without the timer pill's room: for the pill itself. */
    fun topWithoutReserve(margin: Dp): Dp = if (!isPortrait || cutout == 0.dp) margin else max(margin, cutout + 16.dp)
}

val LocalCanvas = compositionLocalOf { CanvasInfo() }

/**
 * Design canvas that scales to fill the real screen.
 *
 * How it works (do not change to graphicsLayer / Modifier.scale, text and blur would get soft):
 *  1. The canvas is [designHeight] (800) dp tall and as wide as the screen's shape allows, but at least
 *     [minWidth] (1280). So scale = screenHeightPx / 800 on any screen 16:10 or wider, and the canvas fills it.
 *     A screen narrower than 16:10 is scaled by its width and letterboxed top and bottom in [letterboxColor].
 *  2. LocalDensity is replaced with density = scale and fontScale = 1f, so 1 design dp = `scale` px
 *     and 1 design sp = 1 design dp. Screens just use the dp values from the spec.
 *  3. The real size and the camera hole depth are provided through [LocalCanvas]; screens never read a constant
 *     width. The box is clipped, so nothing (a scaled face, a blur) spills outside it.
 */
@Composable
fun DesignCanvas(
    modifier: Modifier = Modifier,
    minWidth: Dp = HvDimens.baseWidth,
    designHeight: Dp = HvDimens.designHeight,
    letterboxColor: Color = Color.Black,
    content: @Composable () -> Unit,
) {
    val realDensity = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val cutouts = WindowInsets.displayCutout
    val sideCutoutPx = max(cutouts.getLeft(realDensity, direction), cutouts.getRight(realDensity, direction)).toFloat()
    val topCutoutPx = max(cutouts.getTop(realDensity), cutouts.getBottom(realDensity)).toFloat()

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(letterboxColor),
    ) {
        val screenWidthPx = constraints.maxWidth.toFloat()
        val screenHeightPx = constraints.maxHeight.toFloat()
        val upright = screenHeightPx > screenWidthPx
        val info: CanvasInfo
        val scale: Float
        if (upright) {
            // Upright: the same canvas turned on its side. 800 dp across, at least 1280 tall, taller on a long screen.
            scale = min(screenWidthPx / designHeight.value, screenHeightPx / minWidth.value)
            val height = max(minWidth.value, kotlin.math.floor(screenHeightPx / scale)).dp
            info = CanvasInfo(width = designHeight, height = height, cutout = (topCutoutPx / scale).dp)
        } else {
            scale = min(screenWidthPx / minWidth.value, screenHeightPx / designHeight.value)
            // Fill the width: a wide screen gets a wider canvas instead of side bars. Floor so it never exceeds the screen.
            val width = max(minWidth.value, kotlin.math.floor(screenWidthPx / scale)).dp
            info = CanvasInfo(width = width, height = designHeight, cutout = (sideCutoutPx / scale).dp)
        }
        val designDensity = Density(density = scale, fontScale = 1f)

        CompositionLocalProvider(
            LocalDensity provides designDensity,
            LocalCanvas provides info,
            LocalFormFactor provides if (upright) FormFactor.Portrait else FormFactor.Landscape,
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .requiredSize(info.width, info.height)
                    .clipToBounds(),
            ) {
                content()
            }
        }
    }
}
