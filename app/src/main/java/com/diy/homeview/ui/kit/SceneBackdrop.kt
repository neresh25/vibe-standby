package com.diy.homeview.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * The one background of the app (docs/DESIGN.md §5, DECISIONS D10).
 *
 * Screens no longer paint their own wallpaper. A [GlassBackdropHost] hands its background to this layer as a
 * [SceneEntry], and draws only its content, so every page is transparent over one backdrop that lives for the whole
 * session. Glass surfaces read a small, blurred picture of each scene ([SceneEntry.frost], made once per scene, or once a
 * second for a moving one) and draw the part behind them, so nothing is blurred per frame.
 *
 * Several scenes can be on screen at once (a face sliding over the next one, an app opening over the face, a colour
 * change). They are drawn bottom first: the lowest visible one opaque, each one above it at its own alpha, which is a
 * true crossfade whichever way a swipe goes. Glass mixes its windows of them the same way.
 */
@Stable
class SceneBackdropState {
    internal val entries = mutableStateListOf<SceneEntry>()
    private var nextId = 0L

    /** Where the backdrop is on screen and its size in pixels. Glass works out its window from these. */
    var coordinates: LayoutCoordinates? = null
        internal set
    var size by mutableStateOf(IntSize.Zero)
        internal set

    /** Finished frosts by scene key, so going back to a screen does not blur its scene again. A few full screens at most. */
    private val frostCache = object : LinkedHashMap<Any, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, ImageBitmap>?) = size > FrostCacheSize
    }

    /**
     * The last frost of each scene "family": the same scene with its pools drifted to another spot (a key of the form
     * `base to drift`) looks nearly the same, so its frost stands in at once while the exact one is made. Without it the
     * glass showed its plain placeholder colour for a moment on every drift and every first open (a dark-light-dark flash).
     */
    private val familyFrost = object : LinkedHashMap<Any, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, ImageBitmap>?) = size > FrostCacheSize
    }

    internal fun cachedFrost(key: Any): ImageBitmap? = frostCache[key]
    internal fun standInFrost(key: Any): ImageBitmap? = familyFrost[familyOf(key)]
    internal fun cacheFrost(key: Any, frost: ImageBitmap) {
        frostCache[key] = frost
        familyFrost[familyOf(key)] = frost
    }

    private fun familyOf(key: Any): Any = if (key is Pair<*, *>) key.first ?: key else key

    internal fun newId() = nextId++

    /**
     * 0 to 1: how far Night has darkened the backdrop (and the glass windows of it) to black. Read while drawing; the
     * root sets it from the night state with the night motion token.
     */
    var nightDim: () -> Float = { 0f }

    internal fun add(entry: SceneEntry) { if (entry !in entries) entries.add(entry) }
    internal fun remove(entry: SceneEntry) { entries.remove(entry) }
    internal fun removeOwner(owner: Any, except: SceneEntry? = null) {
        entries.removeAll { it.owner === owner && it !== except }
    }
    internal fun ownerHasEntry(owner: Any) = entries.any { it.owner === owner }

    /**
     * The scenes to draw, bottom first, with the alpha each is drawn at. Read while drawing, so it follows swipes and
     * fades without recomposing anything.
     */
    fun visible(): List<Pair<SceneEntry, Float>> {
        val shown = entries
            .sortedWith(compareBy<SceneEntry>({ it.depth }, { it.id }))
            .mapNotNull { e -> e.alpha().takeIf { it > MinAlpha }?.let { e to it } }
        if (shown.isEmpty()) return shown
        return listOf(shown[0].first to 1f) + shown.drop(1)
    }

    internal fun drawAlpha(entry: SceneEntry): Float = visible().firstOrNull { it.first === entry }?.second ?: 0f

    companion object {
        private const val FrostCacheSize = 12
        private const val MinAlpha = 0.002f
    }
}

/** One background handed to the backdrop by a [GlassBackdropHost]. */
@Stable
class SceneEntry internal constructor(
    internal val id: Long,
    internal val owner: Any,
    val key: Any,
    internal val live: Boolean,
    fadeIn: Boolean,
    layer: SceneLayer,
    content: @Composable () -> Unit,
    fallback: Color,
) {
    internal var layer by mutableStateOf(layer)
    internal var content by mutableStateOf(content)

    /** What glass shows behind it until the frost is ready: the scene's main colour. */
    var fallback by mutableStateOf(fallback)
        internal set

    /** The blurred quarter-size picture of this scene, or null until it is made. */
    var frost: ImageBitmap? by mutableStateOf(null)
        internal set

    /**
     * Average brightness (relative luminance 0..1) of the whole frost, or -1 until known. Glass uses it for its contrast
     * veil: one value per scene, so the veil does not change while a panel moves over brighter or darker parts of it.
     */
    var luminance by mutableFloatStateOf(-1f)
        internal set

    /** 0 to 1 as the frost arrives, so glass never jumps from the plain colour to the picture. */
    internal val frostIn = Animatable(0f)

    /**
     * The frost being replaced, while [frostBlend] runs 0 to 1: a new frost fades in over the old one instead of
     * jumping (a new album cover, the sky drifting). Null when no change is under way.
     */
    internal var previousFrost: ImageBitmap? by mutableStateOf(null)
    internal val frostBlend = Animatable(1f)

    /** 0 to 1 when this scene replaces another of the same host (a new colour): it fades in over the old one. */
    internal val fade = Animatable(if (fadeIn) 0f else 1f)

    /**
     * Completed the first time the scene is drawn, so the frost is made after there is something to read. Not Compose
     * state on purpose: a state read and written while drawing makes the slot redraw itself every frame.
     */
    internal val firstDraw = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** A live scene's picture just changed (a new album cover): remake the frost after this many ms, not at the next tick. */
    internal val refresh = kotlinx.coroutines.channels.Channel<Long>(kotlinx.coroutines.channels.Channel.CONFLATED)

    val depth: Int get() = layer.depth

    fun alpha(): Float = (layer.visibility() * fade.value).coerceIn(0f, 1f)
}

/**
 * Where a host's scene sits: [depth] in the navigation stack (higher is drawn on top) and how visible it is right now,
 * 0 to 1 ([visibility] is read while drawing). AppRoot provides one per screen, the face pager one per page.
 */
@Stable
class SceneLayer(val depth: Int, val visibility: () -> Float)

val LocalSceneLayer = staticCompositionLocalOf { SceneLayer(0) { 1f } }

/** The app's backdrop. Null in previews and thumbnails: there a host draws its own background, as before. */
val LocalSceneBackdrop = staticCompositionLocalOf<SceneBackdropState?> { null }

/** True inside a host whose background is already drawn (by the backdrop or by the host): faces then skip their own. */
val LocalSceneHosted = staticCompositionLocalOf { false }

/** The backdrop itself. Put it once, under everything else, inside the design canvas. */
@Composable
fun SceneBackdrop(state: SceneBackdropState, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                state.coordinates = it
                if (state.size != it.size) state.size = it.size
            },
    ) {
        val ordered = state.entries.sortedWith(compareBy<SceneEntry>({ it.depth }, { it.id }))
        for (entry in ordered) {
            key(entry.id) { SceneSlot(state, entry) }
        }
        // Night: the backdrop fades to black (no full-screen colour filter needed for it).
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = state.nightDim().coerceIn(0f, 1f)) })
    }
}

@Composable
private fun SceneSlot(state: SceneBackdropState, entry: SceneEntry) {
    val full = rememberGraphicsLayer()
    val graphics = LocalGraphicsContext.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = state.drawAlpha(entry)
                // Painted once into a texture and reused: a still backdrop (gradient wash, glows) costs nothing per frame
                // when something small on top moves (a clock hand), instead of several full-screen fills every tick.
                // A moving scene (the sky) changes every frame anyway, so it is drawn directly: caching it would paint
                // it twice per frame.
                compositingStrategy = if (entry.live) {
                    androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                } else {
                    androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                }
            }
            .drawWithContent {
                full.record { this@drawWithContent.drawContent() }
                drawLayer(full)
                if (!entry.firstDraw.isCompleted) entry.firstDraw.complete(Unit)
            },
    ) { entry.content() }

    // The screen turned (or the window changed size): the frost was made for the old shape and would be stretched over
    // the new one until the next refresh (up to 4 s on a live scene, never on a still one). Remake it at once.
    LaunchedEffect(entry) {
        snapshotFlow { state.size }.drop(1).collect { if (it.width > 0 && it.height > 0) entry.refresh.trySend(ResizeSettleMillis) }
    }

    LaunchedEffect(entry) {
        /** A frost made for the backdrop's current size (one from before a rotation does not fit). */
        fun fits(frost: ImageBitmap): Boolean {
            val size = state.size
            return size.width > 0 &&
                frost.width == (size.width / FrostScale).coerceAtLeast(1) &&
                frost.height == (size.height / FrostScale).coerceAtLeast(1)
        }
        var skipFirst = false
        state.cachedFrost(entry.key)?.let { cached ->
            entry.luminance = withContext(Dispatchers.Default) { averageLuminance(cached) }
            entry.frost = cached
            entry.frostIn.snapTo(1f)
            // A still scene whose cached frost fits needs no new one (until the size changes).
            skipFirst = !entry.live && fits(cached)
        } ?: state.standInFrost(entry.key)?.let { near ->
            // The same scene drifted, or seen before: show its frost at once, then make the exact one.
            entry.luminance = withContext(Dispatchers.Default) { averageLuminance(near) }
            entry.frost = near
            entry.frostIn.snapTo(1f)
        }
        /** Reads the scene as it is drawn right now into a new frost, faded in over the one shown. */
        suspend fun makeFrost() {
            val size = state.size
            if (size.width > 0 && size.height > 0) {
                val small = graphics.createGraphicsLayer()
                try {
                    val w = (size.width / FrostScale).coerceAtLeast(1)
                    val h = (size.height / FrostScale).coerceAtLeast(1)
                    small.record(density, direction, IntSize(w, h)) {
                        scale(1f / FrostScale, 1f / FrostScale, pivot = Offset.Zero) { drawLayer(full) }
                    }
                    val shot = small.toImageBitmap()
                    val radius = (with(density) { FrostRadius.toPx() } * 1.15f / FrostScale).roundToInt()
                    val frost = withContext(Dispatchers.Default) {
                        FrostBlur.frost(shot.asAndroidBitmap(), radius, FrostSaturation).asImageBitmap()
                    }
                    entry.luminance = withContext(Dispatchers.Default) { averageLuminance(frost) }
                    val shown = entry.frost
                    if (shown != null && entry.frostIn.value >= 1f) {
                        // Already showing a picture: the new one fades in over it (an extra bitmap draw per tile, only
                        // for the fade).
                        entry.previousFrost = shown
                        entry.frostBlend.snapTo(0f)
                        entry.frost = frost
                        entry.frostBlend.animateTo(1f, HvMotion.time(FrostBlendMillis))
                        entry.previousFrost = null
                    } else {
                        entry.frost = frost
                    }
                    state.cacheFrost(entry.key, frost)
                    if (entry.frostIn.value < 1f) entry.frostIn.animateTo(1f, HvMotion.short())
                } finally {
                    graphics.releaseGraphicsLayer(small)
                }
            }
        }

        while (true) {
            // Made as soon as the scene has been drawn once, so the glass shows its real picture almost at once. (Waiting
            // for the screen to settle first, tried on 2026-11-24, did not make openings smoother and left the plain
            // placeholder colour up for most of a second: a visible dark-light-dark flash.)
            entry.firstDraw.await()
            if (!skipFirst) makeFrost()
            skipFirst = false
            // A moving scene: glass catches up every few seconds (the sky drifts slowly), and only while it is on screen.
            // A still one waits for a change of size.
            val settle = if (entry.live) withTimeoutOrNull(LiveFrostMillis) { entry.refresh.receive() } else entry.refresh.receive()
            if (settle != null) {
                // The picture itself is changing (a new album cover crossfading in): the glass follows the crossfade,
                // a new frost every step, until it has finished. Spotify first sends a grey placeholder and then the
                // real cover; each change starts the count again. (Before 2026-12-07 it waited for the end and the
                // second change queued behind the first: the glass took about 2 s to get the cover's colours.)
                // A scene hidden under another screen catches up only once it shows again.
                snapshotFlow { entry.alpha() > 0f }.first { it }
                var until = android.os.SystemClock.elapsedRealtime() + settle
                // The first step comes quickly (two frames: the scene has been drawn at its new size or with the new cover).
                var step = FirstFollowStepMillis
                while (android.os.SystemClock.elapsedRealtime() < until) {
                    delay(step)
                    step = FrostFollowStepMillis
                    makeFrost()
                    entry.refresh.tryReceive().getOrNull()?.let { until = android.os.SystemClock.elapsedRealtime() + it }
                }
            }
            snapshotFlow { entry.alpha() > 0f }.first { it }
        }
    }
}

/**
 * Registers [background] with the app's backdrop for as long as this is composed, and keeps it up to date. A new [key]
 * fades the new scene in over the old one with the scene motion token, then drops the old one.
 */
@Composable
internal fun rememberSceneEntry(
    state: SceneBackdropState,
    key: Any,
    live: Boolean,
    fallback: Color,
    background: @Composable () -> Unit,
    refreshKey: Any? = null,
    refreshSettleMillis: Long = 0L,
): SceneEntry {
    val owner = remember { Any() }
    val layer = LocalSceneLayer.current
    val entry = remember(key) {
        SceneEntry(state.newId(), owner, key, live, fadeIn = state.ownerHasEntry(owner), layer, background, fallback)
    }
    val lastRefreshKey = remember(entry) { arrayOf(refreshKey) }
    SideEffect {
        if (lastRefreshKey[0] != refreshKey) {
            lastRefreshKey[0] = refreshKey
            entry.refresh.trySend(refreshSettleMillis)
        }
        entry.content = background
        entry.fallback = fallback
        entry.layer = layer
    }
    DisposableEffect(entry) {
        state.add(entry)
        onDispose { /* removed once the next scene has faded in, or with the host below */ }
    }
    LaunchedEffect(entry) {
        if (entry.fade.value < 1f) entry.fade.animateTo(1f, HvMotion.scene())
        state.removeOwner(owner, except = entry)
    }
    DisposableEffect(owner) { onDispose { state.removeOwner(owner) } }
    return entry
}

/**
 * Draws what is behind a glass surface: its window of each visible scene's frost, mixed like the backdrop. [rect] is the
 * surface in backdrop pixels (scaled with any transform on the way), [lens] above 1 magnifies a little, like thick glass.
 */
fun DrawScope.drawFrostWindow(state: SceneBackdropState, rect: Rect, lens: Float = 1f, lightInk: Boolean? = null) {
    val host = state.size
    if (host.width == 0 || host.height == 0 || rect.width <= 0f || rect.height <= 0f) return
    val kx = rect.width / size.width
    val ky = rect.height / size.height
    for ((entry, alpha) in state.visible()) {
        drawRect(entry.fallback, alpha = alpha)
        val frost = entry.frost ?: continue
        val arrived = entry.frostIn.value
        if (arrived <= 0f) continue
        val previous = entry.previousFrost
        val blend = entry.frostBlend.value
        withTransform({
            if (lens != 1f) scale(lens, lens, pivot = center)
            scale(1f / kx, 1f / ky, pivot = Offset.Zero)
            translate(-rect.left, -rect.top)
            scale(host.width / frost.width.toFloat(), host.height / frost.height.toFloat(), pivot = Offset.Zero)
        }) {
            if (previous != null && blend < 1f) {
                // A new frost fading in over the old one (same size: both are made from the same backdrop).
                drawImage(previous, alpha = alpha * arrived, filterQuality = FilterQuality.Low)
                drawImage(frost, alpha = alpha * arrived * blend, filterQuality = FilterQuality.Low)
            } else {
                drawImage(frost, alpha = alpha * arrived, filterQuality = FilterQuality.Low)
            }
        }
        // The contrast floor (DESIGN §6.4): a veil from the whole scene's brightness, blended like the scene itself, so it
        // never changes while panels move and crossfades with the scene when screens change.
        val lum = entry.luminance
        if (lightInk != null && lum >= 0f) {
            val veil = Contrast.veilAlpha(lum, lightInk)
            if (veil > 0f) drawRect(if (lightInk) Color.Black else Color.White, alpha = alpha * arrived * veil)
        }
    }
    val night = state.nightDim()
    if (night > 0f) drawRect(Color.Black, alpha = night.coerceIn(0f, 1f))
}

/** Average relative luminance (0..1) of a frost picture (every fourth pixel each way; it is blurred). */
internal fun averageLuminance(image: ImageBitmap): Float {
    val bitmap = image.asAndroidBitmap()
    var sum = 0f
    var n = 0
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            sum += Contrast.luminance(bitmap.getPixel(x, y))
            n++
            x += 4
        }
        y += 4
    }
    return if (n == 0) 0f else sum / n
}

/** The frost is made at 1/[FrostScale] of the canvas pixels: it is blurred, so detail is not lost, and it is 16x smaller. */
private const val FrostScale = 4

/** The glass blur, in design dp (the value tuned on the S23 with RenderEffect). */
private val FrostRadius = 8.dp

/** Frosted glass makes colours behind it look richer. */
private const val FrostSaturation = 1.4f

private const val LiveFrostMillis = 4000L

/** After a change of size (the screen turned), the glass follows the new layout for this long. */
private const val ResizeSettleMillis = 400L

/** The first new frost after a change: soon, but after the scene has been drawn again. */
private const val FirstFollowStepMillis = 34L

/** While a live scene's picture changes (a new cover), a new frost this often, so the glass follows the crossfade. */
private const val FrostFollowStepMillis = 120L

/** Each new frost fades in over the old one for this long, instead of jumping. */
private const val FrostBlendMillis = 160
