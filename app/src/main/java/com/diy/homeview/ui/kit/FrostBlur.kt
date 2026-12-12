package com.diy.homeview.ui.kit

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * The blur behind every glass surface, done once per background on the CPU (docs/DESIGN.md §6.3). It runs on a small
 * copy of the backdrop (a quarter of the canvas pixels), so it costs a few milliseconds per scene and nothing per frame,
 * and it looks the same on every Android version (RenderEffect needs Android 12).
 *
 * Three box blurs in a row are a close match for a Gaussian. Saturation is raised afterwards, the way frosted glass
 * makes colours behind it look richer.
 */
object FrostBlur {

    /** Blurs [src] (any config) into a new ARGB_8888 bitmap. [radius] is in pixels of [src]. */
    fun frost(src: Bitmap, radius: Int, saturation: Float): Bitmap {
        val soft = if (src.config == Bitmap.Config.ARGB_8888 && src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true)
        val w = soft.width
        val h = soft.height
        val pixels = IntArray(w * h)
        soft.getPixels(pixels, 0, w, 0, 0, w, h)
        val r = radius.coerceAtLeast(1)
        // Three passes of a box of about r/sqrt(3) each give a Gaussian of roughly sigma = r / 2.
        val box = (r / 1.7f).roundToInt().coerceAtLeast(1)
        val tmp = IntArray(pixels.size)
        repeat(3) {
            boxBlur(pixels, tmp, w, h, box, horizontal = true)
            boxBlur(tmp, pixels, w, h, box, horizontal = false)
        }
        if (saturation != 1f) saturate(pixels, saturation)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        if (soft !== src) soft.recycle()
        return out
    }

    /** One running-sum box blur along rows ([horizontal]) or columns, edges clamped. Pixels are opaque-ish ARGB. */
    internal fun boxBlur(input: IntArray, output: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val window = 2 * r + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val c = i.coerceIn(0, length - 1)
                return if (horizontal) line * w + c else c * w + line
            }
            var a = 0; var red = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val p = input[at(i)]
                a += p ushr 24; red += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            }
            for (i in 0 until length) {
                output[at(i)] = ((a / window) shl 24) or ((red / window) shl 16) or ((g / window) shl 8) or (b / window)
                val outP = input[at(i - r)]
                val inP = input[at(i + r + 1)]
                a += (inP ushr 24) - (outP ushr 24)
                red += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                g += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                b += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    /** Pushes each pixel away from its own grey by [amount] (1 = unchanged), the same weights as ColorMatrix.setSaturation. */
    internal fun saturate(pixels: IntArray, amount: Float) {
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val grey = 0.213f * r + 0.715f * g + 0.072f * b
            fun push(c: Int) = (grey + (c - grey) * amount).roundToInt().coerceIn(0, 255)
            pixels[i] = (p and 0xFF000000.toInt()) or (push(r) shl 16) or (push(g) shl 8) or push(b)
        }
    }
}
