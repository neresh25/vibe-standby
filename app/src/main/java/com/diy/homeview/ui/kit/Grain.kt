package com.diy.homeview.ui.kit

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random

/**
 * Film grain for glass: one 128 x 128 tile of white pixels with random alpha (fixed seed), built once, off the
 * main thread, and shared by every tile. Drawn at 3-5% it breaks up colour banding in gradients and is invisible
 * at arm's length.
 */
object Grain {
    private const val SIZE = 128
    private const val SEED = 7L

    @Volatile
    private var cached: ImageBitmap? = null

    private fun build(): ImageBitmap {
        val rnd = Random(SEED)
        val pixels = IntArray(SIZE * SIZE) { (rnd.nextInt(256) shl 24) or 0x00FFFFFF }
        val bmp = Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        return bmp.asImageBitmap()
    }

    fun peek(): ImageBitmap? = cached

    suspend fun load(): ImageBitmap = cached ?: withContext(Dispatchers.Default) { build() }.also { cached = it }

    /** A repeating brush of the grain tile, or null until it has been built. */
    fun brush(bitmap: ImageBitmap): ShaderBrush = ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
}

/** The grain tile, or null for the first moments after start-up. */
@Composable
fun rememberGrain(): ImageBitmap? {
    val state by produceState(Grain.peek()) { value = Grain.load() }
    return state
}
