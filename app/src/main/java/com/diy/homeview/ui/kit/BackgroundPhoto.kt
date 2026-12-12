package com.diy.homeview.ui.kit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * The user's own background picture (Settings > Background > Photo). It is picked with the system Photo Picker (no
 * storage permission), copied once into the app's private files at screen size, and read from there: never the
 * full-resolution original, never on the main thread (docs/DESIGN.md §5.3).
 */
object BackgroundPhoto {
    /** The longest side kept. The backdrop shows it dimmed and the glass blurred, so more pixels buy nothing. */
    private const val MaxSide = 1920

    fun file(context: Context): File = File(context.filesDir, "background.jpg")

    /** Copies the picked picture in, scaled down. False if it could not be read. */
    suspend fun import(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val longest = max(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return@runCatching false
            var sample = 1
            while (longest / (sample * 2) >= MaxSide) sample *= 2
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching false
            val scale = MaxSide.toFloat() / max(bitmap.width, bitmap.height)
            val sized = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
                    .also { if (it !== bitmap) bitmap.recycle() }
            } else {
                bitmap
            }
            val tmp = File(context.filesDir, "background.tmp")
            tmp.outputStream().use { sized.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            sized.recycle()
            tmp.renameTo(file(context))
        }.getOrDefault(false)
    }

    /** Reads the stored picture, or null if there is none. */
    suspend fun load(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        val f = file(context)
        if (!f.exists()) null else runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
    }
}
