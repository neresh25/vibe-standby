package com.diy.homeview.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Whether a scene is dark (white ink on a dark picture) or light (dark ink on a pale one). The system's dark mode is not used. */
enum class Appearance { Dark, Light }

/** The four accent hues. One meaning each: red = today / live / end / error, orange = timers and warnings, green = savings and OK, yellow = weekday and mic. */
enum class Accent { Red, Orange, Green, Yellow }

/**
 * Colour roles. Screens read a role (ink, fill, surface, accent) from [com.diy.homeview.ui.kit.LocalRoles] instead of
 * writing a hex value, so the same code is right on a dark and on a light scene. Values are checked for contrast
 * in docs/ui-consistency-plan.md, section 10.2.
 */
@Immutable
class HvRoles(
    val appearance: Appearance,
    /** Main text and glyphs. */
    val inkPrimary: Color,
    /** Secondary text: rooms, details, captions. */
    val inkSecondary: Color,
    /** Faint, inactive only (days of other months). Never body text. */
    val inkTertiary: Color,
    val inkDisabled: Color,
    /** Chips and unselected discs. */
    val fillSubtle: Color,
    val fillStrong: Color,
    /** A 1 dp rim. */
    val hairline: Color,
    /** The raised thumb of a selection, and the ink on it. */
    val selected: Color,
    val onSelected: Color,
    /** Tonal surfaces for scenes with nothing to refract (black screens, lite mode). */
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    /** Centred panels: queue, devices, developer panel. */
    val surfaceSheet: Color,
) {
    private val dark get() = appearance == Appearance.Dark

    /** The accent as a fill (a dot, a badge, a button). Same on both appearances. */
    fun accentFill(a: Accent): Color = when (a) {
        Accent.Red -> HvColors.todayRed
        Accent.Orange -> HvColors.timerOrange
        Accent.Green -> HvColors.cheaperGreen
        Accent.Yellow -> HvColors.weekdayYellow
    }

    /** The accent as text or a glyph, dark enough to read on a light scene. */
    fun accentInk(a: Accent): Color = if (dark) {
        when (a) {
            Accent.Red -> Color(0xFFFF6961)
            else -> accentFill(a)
        }
    } else {
        when (a) {
            Accent.Red -> Color(0xFFD70015)
            Accent.Orange -> Color(0xFF803C00)
            Accent.Green -> Color(0xFF1E7B34)
            Accent.Yellow -> Color(0xFF8A6D00)
        }
    }

    /** Ink on top of an accent fill. */
    fun onAccent(a: Accent): Color = if (a == Accent.Red) Color.White else Color.Black

    companion object {
        private val Ink = Color(0xFF1C1C1E)

        val Dark = HvRoles(
            appearance = Appearance.Dark,
            inkPrimary = Color.White,
            inkSecondary = HvColors.textSecondary,
            inkTertiary = Color.White.copy(alpha = 0.50f),
            inkDisabled = Color.White.copy(alpha = 0.38f),
            fillSubtle = Color.White.copy(alpha = 0.14f),
            fillStrong = Color.White.copy(alpha = 0.22f),
            hairline = Color.White.copy(alpha = 0.16f),
            selected = Color.White,
            onSelected = Ink,
            surfaceLow = Ink,
            surface = Color(0xFF2C2C2E),
            surfaceHigh = Color(0xFF3A3A3C),
            surfaceSheet = Ink.copy(alpha = 0.95f),
        )

        val Light = HvRoles(
            appearance = Appearance.Light,
            inkPrimary = Ink,
            inkSecondary = Color(0xFF6E6E73),
            inkTertiary = Color(0xFFAEAEB4),
            inkDisabled = Ink.copy(alpha = 0.38f),
            fillSubtle = Ink.copy(alpha = 0.06f),
            fillStrong = Ink.copy(alpha = 0.12f),
            hairline = Ink.copy(alpha = 0.08f),
            selected = Color.White,
            onSelected = Ink,
            surfaceLow = Color(0xFFF2F2F5),
            surface = Color(0xFFE9E9EE),
            surfaceHigh = Color(0xFFDCDCE0),
            surfaceSheet = Color(0xFFF7F7F9).copy(alpha = 0.95f),
        )

        fun of(appearance: Appearance) = if (appearance == Appearance.Dark) Dark else Light
    }
}

/**
 * Colours worked out from a scene's seed (the face tint, the album art, the sky) - the idea of Material's dynamic colour,
 * but taken from the scene, not from the phone's wallpaper. [container] is the fill of an "on" tile and [onContainer] its ink.
 */
@Immutable
class SceneTones(val container: Color, val onContainer: Color) {
    companion object {
        fun of(seed: Color, appearance: Appearance): SceneTones {
            val s = if (seed == Color.Unspecified) Color(0xFF9AA0AC) else seed
            return if (appearance == Appearance.Dark) {
                SceneTones(lerp(s, Color.White, 0.60f).copy(alpha = 0.45f), lerp(s, Color.White, 0.75f))
            } else {
                SceneTones(lerp(s, Color.White, 0.78f), lerp(s, Color.Black, 0.30f))
            }
        }
    }
}
