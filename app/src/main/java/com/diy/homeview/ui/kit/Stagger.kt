package com.diy.homeview.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.HvMotion
import kotlinx.coroutines.delay

/**
 * Arrival choreography: the item fades in and rises [HvMotion.staggerRise] when it first appears, starting
 * [HvMotion.staggerStepMillis] later for each [index] (at most [HvMotion.staggerMaxSteps] steps, so a long list
 * does not take long). Lite mode skips it.
 */
@Composable
fun Modifier.staggerIn(index: Int): Modifier {
    val lite = !LocalAppSettings.current.blurEnabled
    if (lite) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, HvMotion.staggerMaxSteps).toLong() * HvMotion.staggerStepMillis)
        progress.animateTo(1f, HvMotion.nav())
    }
    return graphicsLayer {
        val p = progress.value
        // The fade is applied to each drawing, not through an offscreen layer per item (with a dozen panels arriving,
        // that was a dozen extra GPU passes per frame of every app opening).
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * HvMotion.staggerRise.toPx()
    }
}
