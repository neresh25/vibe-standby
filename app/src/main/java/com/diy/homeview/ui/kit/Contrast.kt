package com.diy.homeview.ui.kit

import kotlin.math.pow

/**
 * The contrast floor for text on glass (docs/DESIGN.md §6.4). Glass shows a blurred picture of whatever is behind it; a
 * bright photo or a sunny sky behind white text would make it unreadable. So each glass surface measures how bright the
 * picture behind it is and lays a veil (black under white ink, white under dark ink) just strong enough for body text to
 * reach [Target] (WCAG AA, 4.5:1). Most of the time the picture is already dark or light enough and the veil is 0.
 */
object Contrast {
    /** WCAG AA for body text. */
    const val Target = 4.5f

    /** Relative luminance of our light ink (white) and dark ink (#1C1C1E). */
    private const val LightInk = 1f
    private const val DarkInk = 0.0123f

    /** WCAG contrast ratio of two relative luminances. */
    fun ratio(a: Float, b: Float): Float {
        val hi = maxOf(a, b)
        val lo = minOf(a, b)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /**
     * How strong a veil is needed over a background of relative luminance [background] so that the ink reaches [Target].
     * [lightInk] = white text (the veil is black), false = dark text (the veil is white). 0 = no veil needed.
     */
    fun veilAlpha(background: Float, lightInk: Boolean): Float {
        val b = background.coerceIn(0f, 1f)
        return if (lightInk) {
            // White on L: (1.05)/(L+0.05) >= T  ->  L <= 1.05/T - 0.05. A black veil scales L by (1 - a).
            val maxL = (LightInk + 0.05f) / Target - 0.05f
            if (b <= maxL) 0f else (1f - maxL / b).coerceIn(0f, 1f)
        } else {
            // Dark ink on L: (L+0.05)/(Ink+0.05) >= T  ->  L >= T*(Ink+0.05) - 0.05. A white veil: L + (1 - L) a.
            val minL = Target * (DarkInk + 0.05f) - 0.05f
            if (b >= minL) 0f else ((minL - b) / (1f - b)).coerceIn(0f, 1f)
        }
    }

    /** Relative luminance of an ARGB pixel (sRGB, alpha ignored). */
    fun luminance(argb: Int): Float {
        fun channel(c: Int): Float {
            val s = c / 255f
            return if (s <= 0.04045f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * channel((argb shr 16) and 0xFF) + 0.7152f * channel((argb shr 8) and 0xFF) +
            0.0722f * channel(argb and 0xFF)
    }
}
