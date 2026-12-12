package com.diy.homeview.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostBlurTest {

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun flatColourStaysFlat() {
        val w = 9; val h = 5
        val c = argb(255, 40, 120, 200)
        val input = IntArray(w * h) { c }
        val out = IntArray(w * h)
        FrostBlur.boxBlur(input, out, w, h, 2, horizontal = true)
        assertTrue(out.all { it == c })
        FrostBlur.boxBlur(out, input, w, h, 2, horizontal = false)
        assertTrue(input.all { it == c })
    }

    @Test
    fun aSharpEdgeIsSoftened() {
        // One row: left half black, right half white. After a blur the pixels next to the edge are in between.
        val w = 10
        val input = IntArray(w) { if (it < 5) argb(255, 0, 0, 0) else argb(255, 255, 255, 255) }
        val out = IntArray(w)
        FrostBlur.boxBlur(input, out, w, 1, 2, horizontal = true)
        val red = out.map { (it shr 16) and 0xFF }
        assertEquals(0, red.first())
        assertEquals(255, red.last())
        assertTrue(red[4] in 1..254 && red[5] in 1..254)
        assertTrue(red.zipWithNext().all { (a, b) -> b >= a }) // still runs dark to light
    }

    @Test
    fun saturationOneChangesNothingAndGreyStaysGrey() {
        val px = intArrayOf(argb(255, 10, 200, 90), argb(255, 128, 128, 128))
        val copy = px.copyOf()
        FrostBlur.saturate(copy, 1f)
        assertTrue(copy.contentEquals(px))
        FrostBlur.saturate(copy, 1.4f)
        assertEquals(px[1], copy[1])
        // A colourful pixel moves away from grey: its green grows, its red shrinks.
        assertTrue(((copy[0] shr 8) and 0xFF) > 200 && ((copy[0] shr 16) and 0xFF) < 10)
    }
}
