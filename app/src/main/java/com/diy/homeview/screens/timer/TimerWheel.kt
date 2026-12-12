package com.diy.homeview.screens.timer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diy.homeview.R
import com.diy.homeview.ui.kit.rememberHaptics
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Every ring has one flat side per number: 0..59. */
internal const val WheelCount = 60
/** Minutes is a 16-sided shape and seconds a 10-sided one, so each shows about 5 numbers. A side carries one number; the numbers roll round as it turns. */
internal const val MinuteSides = 16
internal const val SecondSides = 10

internal fun wrapIndex(i: Int, count: Int = WheelCount): Int = ((i % count) + count) % count

/** The shortest signed step from [from] to [to] on a wheel of [count]: 0 to 59 is -1, 59 to 0 is +1. */
internal fun shortestDelta(from: Int, to: Int, count: Int = WheelCount): Int {
    val d = wrapIndex(to - from, count)
    return if (d > count / 2) d - count else d
}

internal enum class Ring { Minutes, Seconds }

/**
 * Where the wheel is. Its centre is on the right edge of the screen. The outer (minutes) ring is 62% of the wheel's
 * scale in radius, so the top and bottom of the wheel are cut off too; then a blank gap, then the seconds ring.
 * Sideways the scale is the screen height and the centre is halfway down. [upright]: the scale comes from the width
 * (the screen is too narrow for a height-sized wheel) and the wheel sits in the bottom part of the screen, under the time.
 */
internal class WheelGeometry(width: Float, screenHeight: Float, upright: Boolean = false) {
    val height = if (upright) width * 1.25f else screenHeight
    val cx = width + height * 0.05f
    val cy = if (upright) screenHeight - height / 2f else screenHeight / 2f
    private val band = height * 0.16f
    val minStep = (2 * PI / MinuteSides).toFloat()
    val secStep = (2 * PI / SecondSides).toFloat()
    fun stepOf(ring: Ring) = if (ring == Ring.Minutes) minStep else secStep
    private val gap = height * 0.075f
    val minOuter = height * 0.62f
    val minInner = minOuter - band
    val secOuter = minInner - gap
    val secInner = secOuter - band

    fun ringAt(x: Float, y: Float): Ring? {
        val d = hypot(x - cx, y - cy)
        return when {
            d > minOuter || d < secInner -> null
            d >= minInner - (gap / 2f) -> Ring.Minutes
            else -> Ring.Seconds
        }
    }

    /** Angle of a point seen from the centre: 0 at 9 o'clock, positive below, negative above. */
    fun angleOf(x: Float, y: Float): Float = atan2(y - cy, max(cx - x, 1f))
}

private class ActiveFlag { var on = false }

/** Glass facets: white at 20% by the band, 6% at the top and bottom, so the backdrop shows through. */
private val GlassNear = Color.White.copy(alpha = 0.20f)
private val GlassFar = Color.White.copy(alpha = 0.06f)

/**
 * The minute numbers: between title1 (52 sp) and numeralS (88 sp), no style within 2 sp, so a named size on title1.
 * The seconds use title1 itself.
 */
private val MinuteNumberStyle = HvType.title1.copy(fontSize = 64.sp)
private val SecondNumberStyle = HvType.title1

/**
 * The timer wheel: two faceted rings (minutes outside, seconds inside) half off the right screen edge. The number in the
 * flat band at 9 o'clock is the value. Dragging a ring up raises its number; letting go flings it and it settles flat on
 * a number. While [enabled] is false it only follows [minutes] and [seconds] (the running countdown).
 */
@Composable
internal fun TimerWheel(
    minutes: Int,
    seconds: Int,
    enabled: Boolean,
    onChange: (minutes: Int, seconds: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val upright = com.diy.homeview.ui.canvas.LocalCanvas.current.isPortrait
    val minPos = remember { Animatable(minutes.toFloat()) }
    val secPos = remember { Animatable(seconds.toFloat()) }
    val active = remember { ActiveFlag() }
    val latestOnChange by rememberUpdatedState(onChange)
    val minLabels = remember(measurer) { arrayOfNulls<TextLayoutResult>(WheelCount) }
    val secLabels = remember(measurer) { arrayOfNulls<TextLayoutResult>(WheelCount) }
    val minStyle = MinuteNumberStyle
    val secStyle = SecondNumberStyle
    val decay = remember { exponentialDecay<Float>(frictionMultiplier = 0.28f, absVelocityThreshold = 0.6f) }

    // Follow the outside (the running countdown, a reset to 0:00) by the shortest way round.
    LaunchedEffect(minutes, seconds) {
        if (active.on) return@LaunchedEffect
        fun targetOf(a: Animatable<Float, *>, value: Int): Float {
            val here = a.value.roundToInt()
            return (here + shortestDelta(wrapIndex(here), value)).toFloat()
        }
        val m = targetOf(minPos, minutes)
        val s = targetOf(secPos, seconds)
        if (m != minPos.value) launch { minPos.animateTo(m, HvMotion.wheel()) }
        if (s != secPos.value) launch { secPos.animateTo(s, HvMotion.wheel()) }
    }

    // Tell the owner (and the finger) when a new number reaches the band while the user is turning a ring.
    LaunchedEffect(Unit) {
        var lastTick = 0L
        snapshotFlow { wrapIndex(minPos.value.roundToInt()) to wrapIndex(secPos.value.roundToInt()) }
            .distinctUntilChanged()
            .collect { (m, s) ->
                if (!active.on) return@collect
                latestOnChange(m, s)
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastTick >= 35) {
                    haptics.tick()
                    lastTick = now
                }
            }
    }

    fun nudge(ring: Ring, by: Int) {
        val a = if (ring == Ring.Minutes) minPos else secPos
        scope.launch {
            active.on = true
            a.animateTo(a.value.roundToInt() + by.toFloat(), HvMotion.wheel())
            active.on = false
        }
    }

    val wheelLabel = stringResource(R.string.timer_wheel)
    val wheelRunningLabel = stringResource(R.string.timer_wheel_running)
    val minutesUp = stringResource(R.string.timer_wheel_minutes_up)
    val minutesDown = stringResource(R.string.timer_wheel_minutes_down)
    val secondsUp = stringResource(R.string.timer_wheel_seconds_up)
    val secondsDown = stringResource(R.string.timer_wheel_seconds_down)
    val semanticsMod = if (enabled) {
        Modifier.semantics {
            contentDescription = wheelLabel
            customActions = listOf(
                CustomAccessibilityAction(minutesUp) { nudge(Ring.Minutes, 1); true },
                CustomAccessibilityAction(minutesDown) { nudge(Ring.Minutes, -1); true },
                CustomAccessibilityAction(secondsUp) { nudge(Ring.Seconds, 1); true },
                CustomAccessibilityAction(secondsDown) { nudge(Ring.Seconds, -1); true },
            )
        }
    } else {
        Modifier.semantics { contentDescription = wheelRunningLabel }
    }

    Spacer(
        modifier
            .fillMaxSize()
            .then(semanticsMod)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val noTouchZone = HvLayout.backBand.toPx() // the swipe-up-to-go-back zone at the bottom belongs to the app
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    val g = WheelGeometry(size.width.toFloat(), size.height.toFloat(), upright)
                    if (down.position.y > size.height - noTouchZone) return@awaitEachGesture
                    val ring = g.ringAt(down.position.x, down.position.y) ?: return@awaitEachGesture
                    val anim = if (ring == Ring.Minutes) minPos else secPos

                    active.on = true
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { anim.stop() }
                    var pos = anim.value
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, Offset(pos, 0f))

                    val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (slop == null) {
                        scope.launch {
                            anim.animateTo(anim.value.roundToInt().toFloat(), HvMotion.wheel())
                            active.on = false
                        }
                        return@awaitEachGesture
                    }
                    var last = g.angleOf(slop.position.x, slop.position.y)
                    drag(slop.id) { change ->
                        val phi = g.angleOf(change.position.x, change.position.y)
                        // The facet under the finger stays under the finger: finger up = angle shrinks = value grows.
                        pos -= (phi - last) / g.stepOf(ring)
                        last = phi
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { anim.snapTo(pos) }
                        tracker.addPosition(change.uptimeMillis, Offset(pos, 0f))
                        change.consume()
                    }
                    val velocity = tracker.calculateVelocity().x // facets per second
                    scope.launch {
                        if (abs(velocity) > 2f) anim.animateDecay(velocity * 2.5f, decay) // a side is a long way, so a fling carries on further
                        anim.animateTo(anim.value.roundToInt().toFloat(), HvMotion.wheel())
                        active.on = false
                    }
                }
            }
            .drawWithCache {
                val g = WheelGeometry(size.width, size.height, upright)
                val path = Path()
                val seam = 1.5.dp.toPx()
                onDrawBehind {
                    drawRing(g, minPos.value, g.minOuter, g.minInner, g.minStep, seam, path, measurer, minLabels, minStyle, GlassNear, GlassFar)
                    // The blank ring between the two is left clear, so the backdrop shows through; the hub is a dark glass.
                    drawRing(g, secPos.value, g.secOuter, g.secInner, g.secStep, seam, path, measurer, secLabels, secStyle, GlassNear, GlassFar)
                    drawPolygon(g, g.secInner, g.secStep, Color.Black.copy(alpha = 0.28f), path)
                    drawBand(g, g.minOuter, g.minInner, g.minStep, seam, path)
                    drawBand(g, g.secOuter, g.secInner, g.secStep, seam, path)
                }
            },
    )
}

private fun vertex(g: WheelGeometry, r: Float, a: Float) = Offset(g.cx - r * cos(a), g.cy + r * sin(a))

/** One facet: the part of a ring between angles [a0] and [a1], from radius [outer] in to [inner]. */
private fun Path.facet(g: WheelGeometry, outer: Float, inner: Float, a0: Float, a1: Float) {
    reset()
    val p0 = vertex(g, outer, a0)
    val p1 = vertex(g, outer, a1)
    val p2 = vertex(g, inner, a1)
    val p3 = vertex(g, inner, a0)
    moveTo(p0.x, p0.y)
    lineTo(p1.x, p1.y)
    lineTo(p2.x, p2.y)
    lineTo(p3.x, p3.y)
    close()
}

/** The visible half of a polygon with sides [step] wide (flat sides centred on the numbers), filled up to the centre. */
private fun DrawScope.drawPolygon(g: WheelGeometry, radius: Float, step: Float, color: Color, path: Path) {
    path.reset()
    val n = ceil((PI / 2) / step).toInt() + 1
    val from = -(n - 0.5f) * step // vertices at +-half a step, so a flat side sits at 9 o'clock
    val steps = 2 * n - 1
    val start = vertex(g, radius, from)
    path.moveTo(start.x, start.y)
    for (i in 1..steps) {
        val v = vertex(g, radius, from + i * step)
        path.lineTo(v.x, v.y)
    }
    path.lineTo(g.cx, g.cy)
    path.close()
    drawPath(path, color)
}

private fun DrawScope.drawRing(
    g: WheelGeometry,
    pos: Float,
    outer: Float,
    inner: Float,
    step: Float,
    seam: Float,
    path: Path,
    measurer: TextMeasurer,
    labels: Array<TextLayoutResult?>,
    style: TextStyle,
    near: Color,
    far: Color,
) {
    val mid = (outer + inner) / 2f
    val half = step / 2f - (seam / mid) / 2f
    val rowHeight = mid * step
    val base = floor(pos).toInt()
    val quarter = (PI / 2).toFloat()
    val reach = ceil(quarter / step).toInt() + 1
    for (i in -reach..reach) {
        val k = base + i
        val phi = (k - pos) * step
        if (abs(phi) > quarter + step) continue
        val centre = vertex(g, mid, phi)
        if (centre.y < -rowHeight || centre.y > size.height + rowHeight || centre.x > size.width + rowHeight) continue
        val t = (abs(phi) / quarter).coerceAtMost(1f) // 0 at the band, 1 at the very top and bottom
        val e = t * t * (3f - 2f * t) // eased, so things fade and shrink gently instead of in a straight line
        path.facet(g, outer, inner, phi - half, phi + half)
        drawPath(path, lerp(near, far, t))
        drawPath(path, Color.White.copy(alpha = 0.22f - 0.14f * e), style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)) // the rim
        // The edge nearest the band catches the light, like the top of a glass pane.
        path.reset()
        val lit0 = vertex(g, outer, phi - half)
        val lit1 = vertex(g, outer, phi + half)
        path.moveTo(lit0.x, lit0.y)
        path.lineTo(lit1.x, lit1.y)
        drawPath(path, Color.White.copy(alpha = 0.60f * (1f - e)), style = Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))

        val n = wrapIndex(k)
        val label = labels[n] ?: measurer.measure(n.toString(), style).also { labels[n] = it }
        val closeness = (1f - abs(k - pos)).coerceIn(0f, 1f)
        val ink = Color.White.copy(alpha = (0.70f + 0.30f * closeness) * (1f - 0.6f * e))
        val s = 1f + 0.12f * closeness - 0.30f * e // the number in the band is the biggest
        withTransform({ scale(s, s, centre) }) {
            drawText(label, color = ink, topLeft = Offset(centre.x - label.size.width / 2f, centre.y - label.size.height / 2f))
        }
    }
}

/** The bright outline and soft glow round the facet that sits flat at 9 o'clock. */
private fun DrawScope.drawBand(g: WheelGeometry, outer: Float, inner: Float, step: Float, seam: Float, path: Path) {
    val mid = (outer + inner) / 2f
    val half = step / 2f - (seam / mid) / 2f
    path.facet(g, outer, inner, -half, half)
    drawPath(path, Color.White.copy(alpha = 0.10f), style = Stroke(width = 9.dp.toPx(), join = StrokeJoin.Round)) // glow
    drawPath(path, Color.White.copy(alpha = 0.14f))
    drawPath(path, Color.White.copy(alpha = 0.92f), style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
}
