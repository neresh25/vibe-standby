package com.diy.homeview.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** All sizes are design dp on the 800 dp tall canvas (1280 wide on the tablet, wider on long phones). */
object HvDimens {
    /** The tablet's canvas width. The real width is LocalCanvas.current.width (wider on long phone screens). */
    val baseWidth = 1280.dp
    val designHeight = 800.dp

    /** Outer margin of tile grids (Home Modular, Home app). */
    val gridMargin = 32.dp

    /** Outer margin of every other screen. */
    val contentMargin = 48.dp

    val gap = 16.dp
    val tileRadius = HvRadius.tile

    /** Hidden developer panel: hold this top-left square for [hotCornerHoldMillis]. */
    val hotCorner = 80.dp
    const val hotCornerHoldMillis = 3000L
}

/**
 * Where things sit on every screen, so the global chrome never covers content.
 *  - [headerTop]: the top of a screen header (date, title).
 *  - [chromeTop]: keep interactive content below this: the timer pill floats at the top centre.
 *  - [chromeBottom]: keep interactive content above this: the home pill sits at the bottom centre.
 */
object HvLayout {
    val headerTop = 40.dp
    val chromeTop = 72.dp
    val chromeBottom = 56.dp

    /** The band above the bottom edge where a swipe up means "back". Scrolling content must end above it. */
    val backBand = 150.dp
}

/** The only spacings to use, on an 8 dp rhythm (4 for hairline gaps). */
object HvSpace {
    val s4 = 4.dp
    val s8 = 8.dp
    val s12 = 12.dp
    val s16 = 16.dp
    val s24 = 24.dp
    val s32 = 32.dp
    val s48 = 48.dp
    val s64 = 64.dp
}

/**
 * Corner radii. A rounded box inside another uses (outer radius - padding between them), never less than 8 dp.
 * Pills use [full], circles use CircleShape, never a number.
 */
object HvRadius {
    /** Tiles, widgets, the dock, panels and sheets. */
    val tile = 36.dp

    /** Cards and tiles under about 120 dp tall (event cards, stat tiles), and hero artwork (the Ambient view). */
    val card = 28.dp

    /** Artwork of 200 dp and up, thumbnails, app icons, a thumb inside a panel. */
    val inner = 20.dp

    /** Artwork under 200 dp, small badges. */
    val small = 12.dp

    /** Every pill, chip, capsule and thumb: half the shorter side. */
    val full: Shape = RoundedCornerShape(50)
}

/** One shadow level. Alphas are black. See Modifier.hvShadow (step 6.1) for how it is drawn. */
class ElevationSpec(val yOffset: Dp, val blur: Dp, val alphaOnDark: Float, val alphaOnLight: Float)

object HvElevation {
    /** No shadow: glass on a flat dark gradient (the home screen) is lit by its edge highlight only. */
    val none = ElevationSpec(0.dp, 0.dp, 0f, 0f)

    /** Tiles on artwork. */
    val level1 = ElevationSpec(6.dp, 20.dp, 0.22f, 0.10f)

    /** Floating buttons, pills. */
    val level2 = ElevationSpec(8.dp, 24.dp, 0.28f, 0.14f)

    /** Panels, pickers. */
    val level3 = ElevationSpec(16.dp, 48.dp, 0.40f, 0.20f)

    /** Now Playing artwork. */
    val level4 = ElevationSpec(20.dp, 60.dp, 0.45f, 0.45f)
}
