package com.diy.homeview.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.diy.homeview.dev.LocalAppSettings

/**
 * Every dimming layer in the app is drawn here, so there is no flat black anywhere. A vertical gradient: lighter
 * at the top, darker at the bottom. [topAlpha] and [bottomAlpha] are for full glass; lite mode raises both by
 * [LiteExtra] because it has no blur to separate the layers.
 */
@Composable
fun Modifier.gradientScrim(topAlpha: Float, bottomAlpha: Float, tint: Color = Color.Black): Modifier {
    val lite = !LocalAppSettings.current.blurEnabled
    val extra = if (lite) LiteExtra else 0f
    val brush = Brush.verticalGradient(
        listOf(tint.copy(alpha = (topAlpha + extra).coerceAtMost(1f)), tint.copy(alpha = (bottomAlpha + extra).coerceAtMost(1f))),
    )
    return drawBehind { drawRect(brush) }
}

/** A full-size gradient scrim as its own layer. */
@Composable
fun Scrim(topAlpha: Float, bottomAlpha: Float, modifier: Modifier = Modifier, tint: Color = Color.Black) {
    Box(modifier.fillMaxSize().gradientScrim(topAlpha, bottomAlpha, tint))
}

private const val LiteExtra = 0.20f
