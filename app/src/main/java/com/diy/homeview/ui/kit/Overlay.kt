package com.diy.homeview.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.core.animateFloatAsState
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.HvMotion

/** How far an overlay has arrived: 0 = gone, 1 = fully shown. Read it inside draw or graphicsLayer blocks only. */
val LocalOverlayProgress = compositionLocalOf<() -> Float> { { 1f } }

private const val OverlayStartScale = HvMotion.layerScale
private const val UnderBlurSteps = 16

/**
 * Shows [content] as an overlay (picker, developer panel, queue, devices) that opens and closes with a spring
 * instead of popping in. The content stays composed until its exit has finished. Inside it, use
 * [overlayPanel] on the panel and [hvScrim] on the dimming layer. [onFullyOpen] is told true once the open spring has
 * finished and false the moment it starts to close, so what is under a solid overlay can stop drawing while hidden.
 */
@Composable
fun OverlayHost(visible: Boolean, onFullyOpen: (Boolean) -> Unit = {}, content: @Composable () -> Unit) {
    val lite = !LocalAppSettings.current.blurEnabled
    val progress = remember { Animatable(0f) }
    var composed by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            progress.animateTo(1f, HvMotion.overlay(lite))
            onFullyOpen(true)
        } else {
            onFullyOpen(false)
            progress.animateTo(0f, HvMotion.effect(lite))
            composed = false
        }
    }
    if (composed) {
        CompositionLocalProvider(LocalOverlayProgress provides { progress.value.coerceIn(0f, 1f) }, content = content)
    }
}

/** The panel itself: scales 0.94 to 1 and fades in. */
@Composable
fun Modifier.overlayPanel(): Modifier {
    val progress = LocalOverlayProgress.current
    return graphicsLayer {
        val p = progress()
        val s = OverlayStartScale + (1f - OverlayStartScale) * p
        scaleX = s
        scaleY = s
        alpha = p
        // The panel is drawn once into its own layer and only that picture is faded and scaled each frame, instead of
        // re-drawing every gradient and picture in it on every frame of the fade.
        compositingStrategy = CompositingStrategy.Offscreen
    }
}

/**
 * The dimming layer behind a panel: a vertical gradient (never a flat black), fading with the overlay.
 * Lite mode is darker because it has no blur to separate the layers.
 */
@Composable
fun Modifier.hvScrim(): Modifier {
    val progress = LocalOverlayProgress.current
    val lite = !LocalAppSettings.current.blurEnabled
    val top = Color.Black.copy(alpha = if (lite) 0.55f else 0.35f)
    val bottom = Color.Black.copy(alpha = if (lite) 0.75f else 0.55f)
    return drawBehind { drawRect(Brush.verticalGradient(listOf(top, bottom)), alpha = progress()) }
}

/**
 * Blurs whatever this is applied to by 30 dp while an overlay ([active]) is open over it, so the panel reads as a
 * separate, nearer layer. Apply it to the content under the overlay, never to the overlay itself. Not in lite mode.
 */
@Composable
fun Modifier.underOverlay(active: Boolean): Modifier {
    val lite = !LocalAppSettings.current.blurEnabled
    val amount by animateFloatAsState(if (active) 1f else 0f, HvMotion.effect(lite), label = "underOverlay")
    val radius = with(LocalDensity.current) { 30.dp.toPx() }
    if (lite || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    // The blur grows in 16 fixed steps and each step's effect is built once, so nothing is allocated per frame.
    val steps = remember(radius) { arrayOfNulls<BlurEffect>(UnderBlurSteps + 1) }
    return graphicsLayer {
        val step = (amount * UnderBlurSteps).toInt().coerceIn(0, UnderBlurSteps)
        renderEffect = if (step == 0) {
            null
        } else {
            steps[step] ?: BlurEffect(radius * step / UnderBlurSteps, radius * step / UnderBlurSteps, TileMode.Clamp).also { steps[step] = it }
        }
    }
}
