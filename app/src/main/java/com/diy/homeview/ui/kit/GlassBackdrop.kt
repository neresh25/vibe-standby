package com.diy.homeview.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** true = tiles skip the blur and draw flat glass. Used inside face thumbnails, where dozens of blurs would be wasteful. */
val LocalGlassFlat = compositionLocalOf { false }

/** true = this is a face thumbnail being drawn once into a picture: no 3D model, no live motion, nothing that keeps running. */
val LocalFaceThumbnail = compositionLocalOf { false }

/**
 * A screen's background and the glass on it. The [background] is handed to the app's one backdrop
 * ([SceneBackdrop]), which draws it behind every page and gives glass its blurred picture; this host draws only
 * [content], so the page itself is transparent. Swiping or opening a screen then crossfades backgrounds in one place
 * instead of sliding whole wallpapers around (docs/DESIGN.md §5).
 *
 * [live] = the background moves (the weather sky, album art): glass re-reads it once a second instead of once.
 * [refreshKey]: when it changes (a new album cover), glass re-reads a live background [refreshSettleMillis] later
 * (once its crossfade is done) instead of waiting for the next tick.
 * [sceneKey] says when the background is a different picture (a new colour, a new style); a new key fades in with the
 * scene motion token. By default the declared [Scene] is the key.
 *
 * In thumbnails and previews (no backdrop) the host draws the background itself, as one picture.
 */
@Composable
fun GlassBackdropHost(
    background: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    live: Boolean = false,
    sceneKey: Any? = null,
    refreshKey: Any? = null,
    refreshSettleMillis: Long = 0L,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = LocalSceneBackdrop.current
    if (state == null || LocalFaceThumbnail.current) {
        Box(modifier.fillMaxSize()) {
            background()
            CompositionLocalProvider(LocalSceneHosted provides true) { content() }
        }
        return
    }
    val scene = LocalScene.current
    rememberSceneEntry(state, sceneKey ?: scene, live, sceneFallback(scene), background, refreshKey, refreshSettleMillis)
    Box(
        modifier.fillMaxSize().then(
            // Over a moving background (the sky, album art) the page itself is still: cache it as one texture, so each
            // frame of the background does not redraw every panel and the huge text (that cost ~10 ms of render-thread
            // time per frame on the S23). It is drawn again only when something in it changes.
            if (live) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier,
        ),
    ) {
        CompositionLocalProvider(LocalSceneHosted provides true) { content() }
    }
}

/** What glass shows until a scene's frost is ready: its seed, toned toward the glass base. */
internal fun sceneFallback(scene: Scene): Color {
    val seed = if (scene.seed == Color.Unspecified) Color(0xFF9AA0AC) else scene.seed
    return if (scene.appearance == com.diy.homeview.ui.theme.Appearance.Dark) {
        // Close to what the frost of a dark scene looks like, so the switch to the real picture is not a flash.
        lerp(seed, Color(0xFF1C1C1E), 0.80f)
    } else {
        lerp(seed, Color(0xFFF2F2F5), 0.82f)
    }
}
