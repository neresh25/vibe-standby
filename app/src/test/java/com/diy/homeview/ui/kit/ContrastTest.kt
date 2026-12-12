package com.diy.homeview.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {

    @Test
    fun knownRatios() {
        assertEquals(21f, Contrast.ratio(1f, 0f), 0.01f)
        assertEquals(1f, Contrast.ratio(0.3f, 0.3f), 0.001f)
    }

    @Test
    fun darkBackgroundNeedsNoVeilUnderWhite() {
        assertEquals(0f, Contrast.veilAlpha(0.05f, lightInk = true), 0f)
    }

    @Test
    fun brightBackgroundGetsJustEnoughBlackVeilForWhite() {
        for (b in listOf(0.3f, 0.6f, 0.9f, 1f)) {
            val a = Contrast.veilAlpha(b, lightInk = true)
            val veiled = b * (1f - a)
            val r = Contrast.ratio(1f, veiled)
            assertTrue("bg $b gave $r", r >= Contrast.Target - 0.01f)
            assertTrue("veil not stronger than needed at $b", r <= Contrast.Target + 0.05f)
        }
    }

    @Test
    fun darkInkOnDimBackgroundGetsWhiteVeil() {
        val a = Contrast.veilAlpha(0.05f, lightInk = false)
        val veiled = 0.05f + (1f - 0.05f) * a
        assertTrue(Contrast.ratio(veiled, 0.0123f) >= Contrast.Target - 0.01f)
        assertEquals(0f, Contrast.veilAlpha(0.9f, lightInk = false), 0f)
    }

    @Test
    fun luminanceOfWhiteBlackAndGrey() {
        assertEquals(1f, Contrast.luminance(0xFFFFFFFF.toInt()), 0.001f)
        assertEquals(0f, Contrast.luminance(0xFF000000.toInt()), 0.001f)
        assertEquals(0.2158f, Contrast.luminance(0xFF808080.toInt()), 0.002f)
    }
}
