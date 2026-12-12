package com.diy.homeview.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * Every animation in the app uses one of these springs. Rest time for damping 1.0 is about 6.6 / sqrt(stiffness) seconds.
 * Tags: D = derived (follows from a rule), G = starting guess to tune on the device by stepping a screen recording.
 * In lite mode ([lite] = true) every spring is 1.5x stiffer, so it finishes sooner.
 *
 * Four groups, after Material 3 Expressive's motion vocabulary:
 *  - Spatial springs (position and scale): [pressDown], [pressUp], [overlay], [nav], [lyric].
 *  - Effects springs (colour and alpha): [effect], [toggle].
 *  - Time (tweens and loops that follow the clock, not physics): [time], [linearLoop], [pulseLoop] and the named durations.
 *  - Choreography (the fixed scales): [pressedScale], [screenScale], [layerScale], [contentScale] and the others below.
 */
object HvMotion {
    private const val LITE_STIFFNESS_FACTOR = 1.5f

    /**
     * Lite mode for the whole app, set once from the settings (MainActivity). Every spring below uses it unless a caller
     * passes its own, so a screen never has to remember to pass [lite].
     */
    @Volatile
    var liteMode: Boolean = false

    private fun <T> springOf(damping: Float, stiffness: Float, lite: Boolean): SpringSpec<T> =
        spring(dampingRatio = damping, stiffness = if (lite) stiffness * LITE_STIFFNESS_FACTOR else stiffness)

    /** Finger down, to 0.96. About 155 ms, no overshoot. D */
    fun <T> pressDown(lite: Boolean = liteMode): SpringSpec<T> = springOf(1.0f, 1800f, lite)

    /** Finger up, back to 1.0. About 190 ms, must not pass 1.0. D */
    fun <T> pressUp(lite: Boolean = liteMode): SpringSpec<T> = springOf(1.0f, 1200f, lite)

    /** Colour and alpha changes. About 165 ms. D */
    fun <T> effect(lite: Boolean = liteMode): SpringSpec<T> = springOf(1.0f, 1600f, lite)

    /** A tile switching on or off. About 235 ms. G */
    fun <T> toggle(lite: Boolean = liteMode): SpringSpec<T> = springOf(1.0f, 800f, lite)

    /** Pickers and panels: scale 0.94 to 1 with a fade. About 300 ms, a touch of settle. G */
    fun <T> overlay(lite: Boolean = liteMode): SpringSpec<T> = springOf(0.85f, 500f, lite)

    /** Screens opening and closing, and a dragged screen being released. About 350 ms. G */
    fun <T> nav(lite: Boolean = liteMode): SpringSpec<T> = springOf(0.9f, 380f, lite)

    /** The timer wheel settling flat on a number after a drag or fling. About 400 ms, a soft settle. G */
    fun <T> wheel(lite: Boolean = liteMode): SpringSpec<T> = springOf(0.9f, 320f, lite)

    /** The lyric list gliding to the next line. About 600 ms. G */
    fun <T> lyric(lite: Boolean = liteMode): SpringSpec<T> = springOf(1.0f, 120f, lite)

    // Expressive springs: one-off characters with their own bounce. Named here so no screen writes a raw spring.

    /** The timer pill sliding to its place. */
    fun <T> islandPlace(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 260f)

    /** The timer pill turning between a row and a column. */
    fun <T> islandFold(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 300f)

    /** The timer pill growing into its card: width (springy) and height (softer). */
    fun <T> islandGrow(): SpringSpec<T> = spring(dampingRatio = 0.48f, stiffness = 380f)
    fun <T> islandRise(): SpringSpec<T> = spring(dampingRatio = 0.55f, stiffness = 210f)

    /** The lock button: the bounce on tap and the slow fill. */
    fun <T> lockBounce(): SpringSpec<T> = spring(dampingRatio = 0.35f, stiffness = 420f)
    fun <T> lockFill(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 110f)

    /** The emphasised ease used by every time-based change: quick start, long soft landing. */
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Slow crossfades that are about time, not physics (artwork changing, ambient view). A soft ease-out. */
    fun <T> crossfade(millis: Int): TweenSpec<T> = tween(millis, easing = Emphasized)

    /** Small fades, and what spatial motion becomes when the system asks for less motion. */
    fun <T> short(): TweenSpec<T> = tween(shortMillis, easing = Emphasized)

    /** The background crossfading to a new scene, and a clock style or colour change. */
    fun <T> scene(): TweenSpec<T> = tween(sceneMillis, easing = Emphasized)

    /** Entering and leaving Night. */
    fun <T> night(): TweenSpec<T> = tween(nightFadeMillis, easing = Emphasized)

    /** The once-a-minute drift (pixel shift, dim clock, Ambient pools). */
    fun <T> glide(millis: Int = glideMillis): TweenSpec<T> = tween(millis)

    /** The charging light sweep: eases in and out, so the band glides across instead of shooting off. */
    fun <T> intro(): TweenSpec<T> = tween(introMillis, easing = CubicBezierEasing(0.45f, 0f, 0.25f, 1f))

    /** One steady turn (the lock button's spin). */
    fun <T> spinOnce(millis: Int): TweenSpec<T> = tween(millis, easing = LinearEasing)

    const val shortMillis = 150
    const val sceneMillis = 600
    const val glideMillis = 2500
    const val introMillis = 1500
    const val lockSpinMillis = 900

    /**
     * The system's "remove animations" (animator scale 0). Compose already finishes animations at once then; this flag
     * is for the decorative loops we run ourselves (drifting colour pools), which must stop. Set by the root.
     */
    @Volatile
    var reduceMotion: Boolean = false

    const val artBackgroundFadeMillis = 900
    const val artworkFadeMillis = 300
    const val ambientFadeMillis = 1500

    // Time: durations that are about the clock, not physics.
    const val standbyFadeInMillis = 800
    const val standbyFadeOutMillis = 400
    const val standbyGlideMillis = 2500
    const val pixelShiftMillis = 3000
    const val nightFadeMillis = 1500
    const val contentInMillis = 450
    const val contentOutMillis = 250
    const val modelFadeMillis = 220
    const val busySpinMillis = 1000
    const val pulseMillis = 700
    const val skyDriftMillis = 120_000
    const val rainFallMillis = 1100

    /** A plain ease for a clock-driven change. */
    fun <T> time(millis: Int, delayMillis: Int = 0): TweenSpec<T> = tween(millis, delayMillis)

    /** A steady loop at a constant speed (a spinner, drifting clouds, falling rain). */
    fun linearLoop(millis: Int): InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart)

    /** A slow breathing, 0 to 1 and back, for "working on it". */
    fun pulseLoop(): InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(pulseMillis), RepeatMode.Reverse)

    // Choreography: the fixed scales. A thing that moves further starts smaller.
    /** A pressed control. */
    const val pressedScale = 0.96f

    /** A pressed wide target (a lyric line), where 0.96 would be a lot of movement. */
    const val pressedScaleWide = 0.98f

    /** A whole screen opening or leaving, and the timer pill arriving. */
    const val screenScale = 0.90f

    /** The screen under the top one. */
    const val underScreenScale = 0.96f

    /** Panels, pickers and the face pager. */
    const val layerScale = 0.94f

    /** Content swapping inside a screen (Now Playing views, a clock style). */
    const val contentScale = 0.98f

    /** A face page that is leaving or arriving: how much smaller and dimmer it sits. */
    const val pageAwayShrink = 0.06f
    const val pageAwayDim = 0.2f

    /** Items of an arriving screen start this far apart, at most [staggerMaxSteps] of them, each rising [staggerRise]. G */
    const val staggerStepMillis = 35
    const val staggerMaxSteps = 8
    val staggerRise = 16.dp
}
