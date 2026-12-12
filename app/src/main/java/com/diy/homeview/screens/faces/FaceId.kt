package com.diy.homeview.screens.faces

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import com.diy.homeview.R
import com.diy.homeview.ui.theme.HvColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import com.diy.homeview.screens.home.HomeModularFace
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.kit.BackgroundMode

/**
 * The faces that can be shown on the idle screen. Order = swipe order = FaceId.ordinal.
 * Clock is one face with several looks (styles and colours, see ClockFace). Home has colour variants.
 * For Clock the "variant names" are the style names; its colour is picked in the clock editor.
 * [labelRes] and [variantNameRes] are string resources.
 */
enum class FaceId(@StringRes val labelRes: Int, val variantNameRes: List<Int>) {
    Clock(R.string.faces_face_clock, ClockFaceStyle.entries.map { it.labelRes }),
    HomeModular(
        R.string.faces_face_home,
        listOf(R.string.faces_home_amber, R.string.faces_home_teal, R.string.faces_home_purple, R.string.faces_home_silver, R.string.faces_home_graphite),
    ),
    ;

    val variantCount: Int get() = variantNameRes.size
}

/**
 * Draws one face. [timeMillis] is read while drawing (see AnalogClock). Pass a constant for thumbnails.
 */
@Composable
fun FaceContent(
    face: FaceId,
    variant: Int,
    timeMillis: () -> Long,
    modifier: Modifier = Modifier,
    onOpenNowPlaying: () -> Unit = {},
    /** The right half of the Clock face: 0 none, 1 Up Next, 2 weather and Up Next (Clock face only). */
    widgets: Int = 0,
    onOpenWeather: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
) {
    // On a photo or on black the clock's colour moves to its numbers: numbers tuned for a pale swatch would vanish there.
    val clock = if (LocalAppSettings.current.backgroundMode != BackgroundMode.Ambient) ClockVariant.onBlack(variant) else variant
    when (face) {
        FaceId.HomeModular -> HomeModularFace(variant, timeMillis, modifier, onOpenNowPlaying)
        FaceId.Clock -> if (widgets == 0) ClockFace(clock, timeMillis, modifier) else ClockWithWidgets(clock, timeMillis, widgets, onOpenWeather, onOpenCalendar, modifier)
    }
}

/**
 * The main colour of a face variant. Lite mode paints the home screen's background from this (a two-colour
 * gradient) instead of drawing the face itself behind a scrim.
 */
fun faceBackdropColor(face: FaceId, variant: Int): Color = when (face) {
    FaceId.Clock -> clockBackdropColor(variant)
    FaceId.HomeModular -> listOf(HvColors.tintAmber, HvColors.tintTeal, HvColors.tintPurple, HvColors.tintSilver, HvColors.tintGraphite).getOrElse(variant) { HvColors.tintAmber }
}
