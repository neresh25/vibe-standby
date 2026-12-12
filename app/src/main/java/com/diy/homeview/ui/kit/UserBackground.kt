package com.diy.homeview.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.theme.HvMotion
import kotlin.math.max
import kotlin.math.roundToInt

/** What a face or the home screen puts behind its glass, from Settings > Background (docs/DESIGN.md §5.2). */
@Immutable
class UserScene(val scene: Scene, val key: Any, val background: @Composable () -> Unit)

/** Background modes, as saved in AppSettings.backgroundMode. */
object BackgroundMode {
    const val Ambient = 0
    const val Photo = 1
    const val Black = 2
}

/**
 * The scene for a surface that follows the user's background choice. [ambient] is what this surface shows in the
 * default Ambient mode (the clock's colour wash, the home screen's atmosphere), keyed by [ambientKey]. Photo mode shows
 * the user's picture, dimmed and lightly tinted with [seed]; it falls back to Ambient while there is no picture. Black is
 * pure black, and glass on it turns tonal (there is nothing behind it to blur).
 */
@Composable
fun rememberUserScene(
    seed: Color,
    appearance: Appearance,
    ambientKey: Any,
    ambientKind: SceneKind = SceneKind.Atmosphere,
    /** Draws the Ambient backdrop; [drift] (0..59) moves its colour pools a little, a new spot once a minute. */
    ambient: @Composable (drift: Int) -> Unit,
): UserScene {
    val settings = LocalAppSettings.current
    // Ambient pools drift once a minute (a 600 ms crossfade through the backdrop, nothing redraws in between). Off when
    // the system asks for less motion. It also keeps the screen from holding the same picture for hours.
    val minute = rememberMinuteMillis()
    val drift = if (HvMotion.reduceMotion) 0 else ((minute() / 60_000L) % 60L).toInt()
    val photo = if (settings.backgroundMode == BackgroundMode.Photo) rememberBackgroundPhoto(settings.backgroundPhotoStamp) else null
    return when {
        settings.backgroundMode == BackgroundMode.Black ->
            UserScene(Scene(SceneKind.Void, Appearance.Dark, seed), "bg-black") { Box(Modifier.fillMaxSize().background(Color.Black)) }
        photo != null ->
            UserScene(Scene(SceneKind.Artwork, Appearance.Dark, seed), "bg-photo-${settings.backgroundPhotoStamp}-${seed.value}") {
                PhotoBackdrop(photo, seed)
            }
        else -> UserScene(Scene(ambientKind, appearance, seed), ambientKey to drift) { ambient(drift) }
    }
}

/** The stored photo, read once per change and shared by every surface (one bitmap in memory). */
@Composable
private fun rememberBackgroundPhoto(stamp: Long): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState(PhotoCache.get(stamp), stamp) {
        if (value == null) {
            value = BackgroundPhoto.load(context)?.asImageBitmap()?.also { PhotoCache.put(stamp, it) }
        }
    }
    return image
}

private object PhotoCache {
    private var stamp = -1L
    private var image: ImageBitmap? = null
    fun get(s: Long): ImageBitmap? = if (s == stamp) image else null
    fun put(s: Long, i: ImageBitmap) { stamp = s; image = i }
}

/** The photo filling the screen (centre crop), dimmed so white text and glass read on it, with a hint of the seed. */
@Composable
private fun PhotoBackdrop(photo: ImageBitmap, seed: Color) {
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val scale = max(size.width / photo.width, size.height / photo.height)
        val w = (photo.width * scale).roundToInt()
        val h = (photo.height * scale).roundToInt()
        drawImage(
            photo,
            dstOffset = IntOffset(((size.width - w) / 2f).roundToInt(), ((size.height - h) / 2f).roundToInt()),
            dstSize = IntSize(w, h),
        )
        drawRect(Color.Black, alpha = PhotoDim)
        if (seed != Color.Unspecified) drawRect(seed, alpha = PhotoTint, topLeft = Offset.Zero)
    }
}

/** How much the photo is darkened; the contrast floor (DESIGN §6.4) raises it later where a photo is very bright. */
private const val PhotoDim = 0.35f
private const val PhotoTint = 0.10f
