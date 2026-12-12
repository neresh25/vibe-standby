package com.diy.homeview.data.media

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ArtworkResult(val bitmap: ImageBitmap, val colors: ArtworkColors)

/**
 * Reads the main colours of the cover art the media session hands over, with Palette. Nothing is downloaded.
 * Keeps the last few results in memory.
 * If the colours cannot be read, the colours fall back to grey and the screen still shows the blurred artwork.
 */
class ArtworkLoader {
    private val cache = LruCache<String, ArtworkResult>(8)

    /** Colours for artwork the media session already handed over, no download. Cached by [key]. */
    suspend fun fromBitmap(key: String, bitmap: Bitmap): ArtworkResult = withContext(Dispatchers.Default) {
        cache.get(key)?.let { return@withContext it }
        val result = ArtworkResult(bitmap.asImageBitmap(), readColors(bitmap))
        cache.put(key, result)
        result
    }

    private fun readColors(bitmap: Bitmap): ArtworkColors = try {
        val p = Palette.from(bitmap).generate()
        val dominant = p.getDominantColor(0xFF3A3A3C.toInt())
        ArtworkColors(
            dominant = Color(dominant),
            dark = Color(p.getDarkMutedColor(p.getDarkVibrantColor(0xFF111113.toInt()))),
            // A black-and-white cover has no real colour: Palette then picks a faint tint from a few pixels (a grey
            // cover turned the glass olive), so keep it neutral unless enough of the cover is actually coloured.
            vibrant = if (colourfulShare(p) < MinColourfulShare) ArtworkColors.Fallback.vibrant else Color(p.getVibrantColor(dominant)),
        )
    } catch (e: Exception) {
        ArtworkColors.Fallback
    }

    /** How much of the cover (by pixel count) is in clearly coloured swatches, 0 to 1. */
    private fun colourfulShare(p: Palette): Float {
        val swatches = p.swatches
        val total = swatches.sumOf { it.population }.coerceAtLeast(1)
        val coloured = swatches.filter { it.hsl[1] >= 0.25f && it.hsl[2] in 0.12f..0.88f }.sumOf { it.population }
        return coloured.toFloat() / total
    }

    private companion object {
        const val MinColourfulShare = 0.10f
    }
}
