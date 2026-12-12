package com.diy.homeview.screens.faces

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockOptionsTest {

    @Test
    fun everyFieldRoundTripsThroughPackAndUnpack() {
        for (black in listOf(true, false)) for (weight in 0..2) for (shape in 0..2) for (numbers in 0..ClockOptions.MaxNumbers) {
            val o = ClockOptions(black, weight, shape, numbers)
            assertEquals(o, ClockOptions.unpack(o.pack()))
        }
    }

    @Test
    fun changingOneFieldKeepsTheOthers() {
        // The editor does options.copy(weight = ...); the numbers colour must survive it.
        val o = ClockOptions(blackBackground = false, weight = 1, shape = 2, numbers = 5)
        val back = ClockOptions.unpack(o.copy(weight = 0).pack())
        assertEquals(5, back.numbers)
        assertEquals(2, back.shape)
        assertFalse(back.blackBackground)
    }

    @Test
    fun theOlderFourStylesStartOnAColourBackgroundAndTheSamsungStylesOnBlack() {
        for (style in listOf(ClockFaceStyle.BigNumerals, ClockFaceStyle.Embossed, ClockFaceStyle.Minimal, ClockFaceStyle.Digital)) {
            assertFalse(style.name, ClockOptions.unpack(ClockOptions.defaultFor(style.ordinal)).blackBackground)
        }
        for (style in listOf(ClockFaceStyle.Stacked, ClockFaceStyle.Shape, ClockFaceStyle.Outline)) {
            assertTrue(style.name, ClockOptions.unpack(ClockOptions.defaultFor(style.ordinal)).blackBackground)
        }
    }

    @Test
    fun anOlderStyleWithNothingSavedPaintsItsSwatchAsBeforeWithAutomaticNumbers() {
        val swatch = 3 // pink
        val v = ClockVariant.encode(ClockFaceStyle.Embossed.ordinal, swatch, ClockOptions.defaultFor(ClockFaceStyle.Embossed.ordinal))
        val look = ClockVariant.look(v)
        assertEquals(ClockSwatches[swatch].background, look.background)
        assertNull(look.numbers)
        assertFalse(look.blackMode)
    }

    @Test
    fun aSamsungStyleOnBlackKeepsItsDigitColourFromTheSwatch() {
        // Saved before the numbers colour existed: bits are just background (black), weight and shape.
        val saved = ClockOptions(blackBackground = true, weight = 2, shape = 0).pack()
        val green = ClockVariant.look(ClockVariant.encode(ClockFaceStyle.Shape.ordinal, 0, saved))
        assertEquals(Color.Black, green.background)
        assertEquals(ClockSwatches[0].background, green.numbers)
        // The two dark swatches would vanish on black, so their digits are white.
        val graphite = ClockVariant.look(ClockVariant.encode(ClockFaceStyle.Stacked.ordinal, 6, saved))
        assertEquals(Color.White, graphite.numbers)
    }

    @Test
    fun blackBackgroundIsTrueBlackAndColourBackgroundIsTheSwatch() {
        val black = ClockVariant.encode(ClockFaceStyle.Digital.ordinal, 3, ClockOptions(blackBackground = true).pack())
        assertEquals(Color(0xFF000000), ClockVariant.background(black))
        val colour = ClockVariant.encode(ClockFaceStyle.Digital.ordinal, 3, ClockOptions(blackBackground = false).pack())
        assertEquals(ClockSwatches[3].background, ClockVariant.background(colour))
        // The Black swatch itself is true black too (pixels off on OLED).
        assertEquals(Color(0xFF000000), ClockSwatches.first { it.name == "Black" }.background)
    }

    @Test
    fun aChosenNumbersColourWinsOnAColourBackgroundAndAutoStaysAutomatic() {
        val white = ClockOptions(blackBackground = false, numbers = ClockOptions.NumbersWhite)
        assertEquals(Color.White, ClockVariant.look(ClockVariant.encode(0, 1, white.pack())).numbers)
        val coral = ClockOptions(blackBackground = false, numbers = 2 + 1) // swatch index 1
        assertEquals(ClockSwatches[1].background, ClockVariant.look(ClockVariant.encode(0, 5, coral.pack())).numbers)
        assertNull(ClockVariant.look(ClockVariant.encode(0, 5, ClockOptions(blackBackground = false).pack())).numbers)
    }
}
