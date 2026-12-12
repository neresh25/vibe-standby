package com.diy.homeview.screens.faces

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.LocalFaceThumbnail
import com.diy.homeview.ui.kit.LocalGlassFlat
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.fixedClockMillis
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Small pictures of the faces, each made once. A face is drawn live for a moment (one face at a time, so the screen never
 * has to build eight faces together), copied into a picture the size of its thumbnail, and then only the picture is kept
 * on screen: nothing in a thumbnail runs or redraws after that. Held by [FacesHost], so reopening the picker is instant.
 */
@Stable
class FaceThumbCache {
    private val pictures = mutableStateMapOf<String, ImageBitmap>()

    /** Only one face is drawn live at a time. */
    internal val turn = Mutex()

    operator fun get(key: String): ImageBitmap? = pictures[key]

    internal fun put(key: String, picture: ImageBitmap) {
        // Every colour a style has ever had leaves a picture behind; start over rather than grow without end.
        if (pictures.size >= MaxPictures) pictures.clear()
        pictures[key] = picture
    }

    private companion object {
        const val MaxPictures = 48
    }
}

val LocalFaceThumbCache = staticCompositionLocalOf { FaceThumbCache() }

/** The gap between thumbnails in a row. */
internal val ThumbGap = HvSpace.s24

/** The thumbnail's ring: thick and white when chosen, a hairline otherwise. */
private val SelectedRing = 3.dp
private val Rim = 1.dp

/**
 * A picture of a face, frozen at 10:09:36, the classic watch-photo time. Tap to choose. The size defaults to the real screen's
 * shape at [height], so the face fits exactly.
 */
@Composable
fun FaceThumbnail(
    face: FaceId,
    variant: Int,
    caption: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp,
    width: Dp = height * (LocalCanvas.current.width / LocalCanvas.current.height),
    /** Shown under the caption (the picker puts its "Customise" button here). */
    footer: (@Composable () -> Unit)? = null,
) {
    val canvas = LocalCanvas.current
    val cache = LocalFaceThumbCache.current
    val key = remember(face, variant, canvas.width, canvas.height, width) {
        "${face.name}/$variant/${canvas.width.value}x${canvas.height.value}/${width.value}"
    }
    val shape = RoundedCornerShape(HvRadius.inner)
    val picture = cache[key]
    val roles = LocalRoles.current
    Column(modifier, horizontalAlignment = Alignment.Start) {
        Box(
            Modifier
                .pressScale(onClick = onClick, description = caption)
                .semantics { this.selected = selected }
                .size(width, height)
                .clip(shape)
                .background(roles.fillSubtle),
        ) {
            if (picture != null) {
                Image(picture, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            } else {
                FaceSnapshot(key, face, variant, width, height, cache)
            }
            // The ring goes on top of the picture, or the picture would cover it.
            Box(Modifier.fillMaxSize().border(if (selected) SelectedRing else Rim, if (selected) roles.selected else roles.hairline, shape))
        }
        Text(caption, style = HvType.caption.copy(color = roles.inkSecondary), modifier = Modifier.padding(top = HvSpace.s8, start = HvSpace.s4))
        footer?.invoke()
    }
}

/**
 * Draws the face live, off screen, for the few frames it takes to settle, and stores a thumbnail-sized picture of it in
 * [cache]. The face is recorded into a graphics layer at the thumbnail's size and never drawn to the screen itself.
 */
@Composable
private fun FaceSnapshot(key: String, face: FaceId, variant: Int, width: Dp, height: Dp, cache: FaceThumbCache) {
    val canvas = LocalCanvas.current
    val density = LocalDensity.current
    val layer = rememberGraphicsLayer()
    val frozen = remember { fixedClockMillis(10, 9, 36) }
    val pictureSize = remember(width, height, density) { with(density) { IntSize(width.roundToPx(), height.roundToPx()) } }
    var live by remember(key) { mutableStateOf(false) }

    LaunchedEffect(key) {
        cache.turn.withLock {
            if (cache[key] != null) return@withLock
            live = true
            // Let the face compose, lay out and draw (a few frames), then copy it.
            repeat(3) { withFrameNanos { } }
            cache.put(key, layer.toImageBitmap())
        }
    }

    if (live) {
        Box(
            Modifier
                .requiredSize(canvas.width, canvas.height)
                .drawFaceInto(layer, pictureSize),
        ) {
            // Flat glass and no 3D or motion: the face only has to look right once.
            CompositionLocalProvider(LocalGlassFlat provides true, LocalFaceThumbnail provides true) {
                FaceContent(face, variant, { frozen })
            }
        }
    }
}

/** Records this node's content, shrunk to [pictureSize], into [layer] and draws nothing on screen. */
private fun Modifier.drawFaceInto(layer: GraphicsLayer, pictureSize: IntSize): Modifier = drawWithContent {
    val shrink = pictureSize.width / size.width
    layer.record(size = pictureSize) {
        scale(shrink, shrink, pivot = Offset.Zero) { this@drawWithContent.drawContent() }
    }
}
