package com.diy.homeview.ui.kit

import android.graphics.BlurMaskFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import com.diy.homeview.ui.theme.ElevationSpec

/**
 * A soft shadow under [shape], drawn behind the element. The shape itself is cut out of the shadow
 * (ClipOp.Difference), so it never shows through glass. Put this before any clip, or it is cut off.
 * [onDark] picks the stronger alpha used over dark or colourful backgrounds.
 */
fun Modifier.hvShadow(spec: ElevationSpec, shape: Shape, onDark: Boolean = true): Modifier = drawWithCache {
    val path = Path().apply {
        when (val outline = shape.createOutline(size, layoutDirection, this@drawWithCache)) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
    val alpha = if (onDark) spec.alphaOnDark else spec.alphaOnLight
    if (alpha <= 0f) return@drawWithCache onDrawBehind { }
    val blurPx = spec.blur.toPx()
    val offsetY = spec.yOffset.toPx()
    val paint = Paint().apply {
        color = Color.Black.copy(alpha = alpha)
        // A Gaussian with sigma = blur / 2 reaches about `blur` px from the edge.
        asFrameworkPaint().maskFilter = BlurMaskFilter((blurPx / 2f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
    }
    onDrawBehind {
        clipPath(path, ClipOp.Difference) {
            translate(top = offsetY) {
                drawIntoCanvas { it.drawPath(path, paint) }
            }
        }
    }
}
