package com.diy.homeview.screens.timer

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.diy.homeview.R
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.IconButton
import com.diy.homeview.ui.kit.IconButtonSize
import com.diy.homeview.ui.kit.IconStyle
import com.diy.homeview.ui.kit.rememberHaptics
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.delay

// The pill is tinted with the Timer screen's own seed (TimerSeed, TimerScreen.kt), so the two are the same blue.
/** White ink on the blue glass on every scene (light or dark), so it is pinned to the dark roles. */
private val PillInk = HvRoles.Dark.inkPrimary
private val CollapsedWidth = 300.dp
private val CollapsedHeight = 76.dp

/** Round the camera hole (upright): the island's size, the gap left for the hole, and where the hole's centre is. */
private val IslandWidth = 320.dp
/** Round the hole: the air between the time (or the icon) and the island's rounded end. */
private val IslandEdgePad = 32.dp
private val IslandHeight = 64.dp
private val IslandHoleGap = 84.dp
private val IslandGlyph = 32.dp
private const val IslandHoleCentre = 0.55f
private val IslandHoleRoom = 48.dp

/** Upright, what a screen keeps free at its top while the pill is there (AppRoot adds it to the canvas's top margin). */
internal val TimerPillRoom = CollapsedHeight + HvSpace.s16
private val ExpandedWidth = 480.dp
private val ExpandedHeight = 190.dp
/** On a face the open island is a short wide bar. */
private val CompactExpandedWidth = 460.dp
private val CompactExpandedHeight = 96.dp
/** The thin vertical capsule beside the camera hole. */
private val StripHeight = 150.dp
private val StripMinWidth = 44.dp
private val StripMaxWidth = 76.dp
/** Keeps the strip this far in from the side margin, clear of the camera hole. */
private val StripInset = 14.dp
/**
 * The open (non-compact) island's corner. Collapsed and compact-open shapes are full pills (half the height, worked out
 * below); this one is a rounded card, not a pill.
 */
private val IslandRadius = 46.dp
private val PillGlyph = 38.dp
private val StripGlyph = 26.dp
/** The thin stack: icon, then the minutes and seconds close together. */
private val StripStackGap = 2.dp
private val StripGlyphGap = 6.dp
private val IslandGap = 28.dp

/** The open island's time: between title2 (41.6 sp) and title1 (52 sp), no style within 2 sp, so a named size. */
private val IslandTimeLarge: TextStyle = HvType.clockStyle(HvType.title1).copy(fontSize = 48.sp)

/**
 * A small countdown that stays at the top of every screen while a timer is running (or has finished) and the Timer app
 * is not open. Tap it and it swells like a drop of water into a bigger glass island with Pause / Resume and Stop; tap
 * anywhere else (or wait 8 seconds) and it settles back. The width and the height spring at different speeds, so the
 * shape stretches and wobbles a little as it grows.
 */
@Composable
fun TimerPill(modifier: Modifier = Modifier, onFace: com.diy.homeview.screens.faces.FaceId? = null) {
    val repo = LocalAppData.current.timers
    val live by repo.timers.collectAsState()
    val lite = !LocalAppSettings.current.blurEnabled
    val haptics = rememberHaptics()
    val canvas = LocalCanvas.current
    val cornerMargin = canvas.side(HvDimens.contentMargin)
    // On any face the pill stays slim, so it opens as a short wide bar; not round the camera hole (the bar would cover it).
    val compact = onFace != null && !(canvas.isPortrait && canvas.cutout > 0.dp)
    // On a face the pill moves out of the way. With a camera hole (the phone) it becomes a thin vertical capsule in the
    // blank strip beside the hole, top-left; without one (the tablet) it goes to the top-right corner. It may overlap
    // the Home face tiles when it opens.
    // Upright the camera hole is at the top centre: the pill drops in just under it instead (D17), never beside it.
    val upright = canvas.isPortrait
    // Upright with a camera hole: the pill wraps round the hole like a black island, the clock on its left and the time
    // on its right (Neresh, 2026-11-24). It lives in the strip beside the hole, so screens keep their full height.
    val island = upright && canvas.cutout > 0.dp
    // Where the hole really is, from Android (the screen's centre and the cutout's middle when it does not say): the
    // island is centred on it, so the icon and the time sit either side of it.
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val holeRect = remember(island, canvas) {
        if (island && android.os.Build.VERSION.SDK_INT >= 29) {
            view.rootWindowInsets?.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty }
        } else {
            null
        }
    }
    val holeDx = holeRect?.let { with(density) { (it.exactCenterX() - view.rootView.width / 2f).toDp() } } ?: 0.dp
    val holeCentreY = holeRect?.let { with(density) { it.exactCenterY().toDp() } } ?: canvas.cutout * IslandHoleCentre
    // The gap left for the hole: wide enough for this phone's hole, with air either side.
    val holeGap = holeRect?.let { with(density) { maxOf(IslandHoleGap, it.width().toDp() + HvSpace.s24) } } ?: IslandHoleGap
    val vertical = onFace != null && canvas.cutout > 0.dp && !upright
    val stripWidth = (canvas.side(HvDimens.gridMargin) - StripInset).coerceIn(StripMinWidth, StripMaxWidth)
    val expandedWidth = if (compact) CompactExpandedWidth else ExpandedWidth
    // Round the hole the open island is taller, so its time sits below the hole.
    val expandedHeight = when { compact -> CompactExpandedHeight; island -> ExpandedHeight + IslandHoleRoom; else -> ExpandedHeight }
    // -1 = left strip, 0 = top centre, 1 = top-right corner: a soft spring, so switching faces makes the pill glide across.
    val place by animateFloatAsState(
        when { vertical -> -1f; island -> 0f; onFace != null -> 1f; else -> 0f },
        HvMotion.islandPlace(), label = "pillPlace",
    )
    val verticalT by animateFloatAsState(if (vertical) 1f else 0f, HvMotion.islandFold(), label = "pillVertical")
    val pillWidth = lerp(CollapsedWidth, stripWidth, verticalT.coerceIn(0f, 1f))
    val collapsedHeight = if (island) IslandHeight else lerp(CollapsedHeight, StripHeight, verticalT.coerceIn(0f, 1f))
    // The island is centred on the hole (about halfway down the cutout's depth).
    val topPad = when {
        island -> (holeCentreY - IslandHeight / 2).coerceAtLeast(HvSpace.s4)
        upright -> canvas.topWithoutReserve(HvSpace.s16)
        else -> lerp(HvSpace.s16, HvSpace.s24, verticalT.coerceIn(0f, 1f))
    }
    // Keep the last timer while the pill animates out, so its text does not change to nothing mid-exit.
    var held by remember { mutableStateOf(live) }
    SideEffect { if (live.isNotEmpty()) held = live }
    val timer = (if (live.isNotEmpty()) live else held).firstOrNull()

    var expanded by remember { mutableStateOf(false) }
    var poke by remember { mutableIntStateOf(0) } // a button press keeps the island open a bit longer
    LaunchedEffect(live.isEmpty()) { if (live.isEmpty()) expanded = false }
    LaunchedEffect(expanded, poke) {
        if (expanded) {
            delay(8000)
            expanded = false
        }
    }

    // The seconds shown change once a second while running; nothing wakes up when paused.
    var shownSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(timer?.id, timer?.running, timer?.remainingAtStartMs, timer?.finished) {
        val t = timer ?: return@LaunchedEffect
        if (!t.running) {
            shownSec = ((t.remainingAtStartMs + 999) / 1000).toInt()
            return@LaunchedEffect
        }
        while (true) {
            val rem = t.remainingMs(SystemClock.elapsedRealtime())
            shownSec = ((rem + 999) / 1000).toInt()
            if (rem <= 0) break
            delay(rem - ((rem - 1) / 1000) * 1000)
        }
    }
    val timesUp = stringResource(R.string.timer_times_up)
    val text = when {
        timer == null -> ""
        timer.finished -> timesUp
        else -> formatRemaining(shownSec * 1000L)
    }
    val upShort = stringResource(R.string.timer_pill_up)

    // Round the hole the island is as wide as the time needs: each half holds the widest time of its kind ("00:00", or
    // "0:00:00" past an hour, or "Time's up"), so the island never changes size from one second to the next and the last
    // digit never touches its rounded end.
    val islandTimeStyle = HvType.clockStyle(HvType.title2).copy(fontWeight = FontWeight.SemiBold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val widest = when {
        timer?.finished == true -> timesUp
        text.count { it == ':' } > 1 -> "0:00:00"
        else -> "00:00"
    }
    val islandHalf = remember(widest, islandTimeStyle, density) {
        with(density) { measurer.measure(widest, islandTimeStyle).size.width.toDp() } + IslandEdgePad
    }
    val collapsedWidth = if (island) maxOf(IslandWidth, holeGap + islandHalf * 2) else pillWidth

    Box(modifier.fillMaxSize()) {
        // Tapping anywhere else closes the island. Only exists while it is open, so it never blocks anything otherwise.
        if (expanded) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { expanded = false } })
        }

        // Drops in from the top with a small scale and fade, and leaves the same way.
        AnimatedVisibility(
            visible = live.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topPad),
            enter = slideInVertically(HvMotion.overlay<IntOffset>(lite)) { -it } +
                scaleIn(HvMotion.overlay<Float>(lite), initialScale = HvMotion.screenScale) + fadeIn(HvMotion.effect<Float>(lite)),
            exit = slideOutVertically(HvMotion.effect<IntOffset>(lite)) { -it } +
                scaleOut(HvMotion.effect<Float>(lite), targetScale = HvMotion.screenScale) + fadeOut(HvMotion.effect<Float>(lite)),
        ) {
            // Width leads with a quick, wobbly spring; height follows with a slower one: that is the "water".
            val grow by animateFloatAsState(if (expanded) 1f else 0f, HvMotion.islandGrow(), label = "islandWidth")
            val rise by animateFloatAsState(if (expanded) 1f else 0f, HvMotion.islandRise(), label = "islandHeight")
            val width = lerp(collapsedWidth, expandedWidth, grow.coerceAtLeast(0f))
            val height = lerp(collapsedHeight, expandedHeight, rise.coerceAtLeast(0f))
            // Collapsed it is a full pill (half its height, or half the strip's width); compact-open too (half of 96).
            val pillRadius = minOf(CollapsedHeight / 2, collapsedWidth / 2)
            val openRadius = if (compact) CompactExpandedHeight / 2 else IslandRadius
            val cornerRadius = lerp(pillRadius, openRadius, rise.coerceIn(0f, 1f))

            GlassTile(
                Modifier
                    // Glides to the left strip, the top centre or the top-right corner, keeping that edge fixed as it grows.
                    // The lambda form reads the glide at placement, so moving alone does not recompose the island.
                    .offset {
                        val x = if (place >= 0f) (canvas.width / 2 - cornerMargin - width / 2) * place else (canvas.width / 2 - HvSpace.s8 - width / 2) * place
                        // Round the hole: centred on it, but never pushed off the screen (a hole near a corner).
                        val limit = (canvas.width / 2 - width / 2 - HvSpace.s8).coerceAtLeast(0.dp)
                        val dx = if (island) holeDx.coerceIn(-limit, limit) else 0.dp
                        IntOffset((x + dx).roundToPx(), 0)
                    }
                    .size(width, height),
                shape = RoundedCornerShape(cornerRadius),
                onClick = if (expanded) null else ({ haptics.tick(); expanded = true }),
                // See-through blue; the blur is not available here, so no stronger or white screens lose the ink. Round the
                // camera hole it is solid black, so the hole disappears into it.
                tint = if (island) Color.Black else TimerSeed.copy(alpha = 0.55f),
                liquid = true,
                tonal = false,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // While open, a tap on the island's own empty space closes it (the buttons take their own taps).
                        .then(if (expanded) Modifier.pointerInput(Unit) { detectTapGestures { expanded = false } } else Modifier),
                ) {
                    val smallAlpha = Modifier.graphicsLayer { alpha = (1f - grow * 2f).coerceIn(0f, 1f) * (1f - verticalT.coerceIn(0f, 1f)) }
                    val timeStyle = HvType.clockStyle(HvType.title2).copy(fontWeight = FontWeight.SemiBold, color = PillInk)
                    if (island) {
                        // Round the hole: each side is the space from the hole's edge (half a gap from the island's centre,
                        // which is the hole's centre) to the island's rounded end; the icon and the time each sit in the
                        // middle of their side (Neresh, 2026-11-24), and neither ever runs under the hole.
                        Box(Modifier.fillMaxSize().then(smallAlpha)) {
                            Box(Modifier.fillMaxWidth(0.5f).fillMaxHeight().align(Alignment.CenterStart).padding(end = holeGap / 2), contentAlignment = Alignment.Center) {
                                GlyphIcon(Glyph.Clock, size = IslandGlyph, tint = PillInk)
                            }
                            Box(Modifier.fillMaxWidth(0.5f).fillMaxHeight().align(Alignment.CenterEnd).padding(start = holeGap / 2), contentAlignment = Alignment.Center) {
                                Text(text, maxLines = 1, softWrap = false, style = timeStyle)
                            }
                        }
                    } else {
                        // Small: icon and time.
                        Row(Modifier.align(Alignment.Center).then(smallAlpha), verticalAlignment = Alignment.CenterVertically) {
                            GlyphIcon(Glyph.Clock, size = PillGlyph, tint = PillInk)
                            Spacer(Modifier.width(HvSpace.s12))
                            Text(text, maxLines = 1, softWrap = false, style = timeStyle)
                        }
                    }

                    // Small and thin (beside the camera hole): the clock icon with the time stacked under it.
                    Column(
                        Modifier.align(Alignment.Center).graphicsLayer { alpha = (1f - grow * 2f).coerceIn(0f, 1f) * verticalT.coerceIn(0f, 1f) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(StripStackGap),
                    ) {
                        GlyphIcon(Glyph.Clock, size = StripGlyph, tint = PillInk)
                        Spacer(Modifier.height(StripGlyphGap))
                        for (part in if (timer?.finished == true) listOf(upShort) else text.split(":")) {
                            Text(
                                part, maxLines = 1, softWrap = false,
                                style = HvType.clockStyle(HvType.label).copy(fontWeight = FontWeight.SemiBold, color = PillInk),
                            )
                        }
                    }

                    // Big: the time, then Stop and Pause / Resume.
                    if (grow > 0.05f && timer != null) {
                        val shown = Modifier
                            .align(if (island) Alignment.BottomCenter else Alignment.Center)
                            .padding(bottom = if (island) HvSpace.s24 else 0.dp)
                            .graphicsLayer { alpha = (grow * 2f - 1f).coerceIn(0f, 1f) }
                        val stop = { repo.cancel(timer.id); expanded = false }
                        val pause: () -> Unit = { repo.pause(timer.id); poke++ }
                        val resume: () -> Unit = { repo.resume(timer.id); poke++ }
                        if (compact) {
                            Row(shown, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(IslandGap)) {
                                IslandTime(text, HvType.clockStyle(HvType.title2))
                                IslandButtons(timer, shownSec > 0, stop, pause, resume)
                            }
                        } else {
                            Column(shown, horizontalAlignment = Alignment.CenterHorizontally) {
                                IslandTime(text, IslandTimeLarge)
                                Box(Modifier.padding(top = HvSpace.s12)) { IslandButtons(timer, shownSec > 0, stop, pause, resume) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandTime(text: String, style: TextStyle) {
    Text(
        text, maxLines = 1, softWrap = false,
        style = style.copy(fontWeight = FontWeight.SemiBold, color = PillInk),
    )
}

/** Stop (or Dismiss when the time is up) and Pause / Resume, as white-on-glass round buttons. */
@Composable
private fun IslandButtons(timer: com.diy.homeview.data.timer.TimerItem, canResume: Boolean, onStop: () -> Unit, onPause: () -> Unit, onResume: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(IslandGap)) {
        IconButton(
            Glyph.Close, stringResource(if (timer.finished) R.string.timer_dismiss else R.string.timer_stop), onClick = onStop,
            size = IconButtonSize.Medium, style = IconStyle.Glass,
        )
        if (!timer.finished) {
            if (timer.running) {
                IconButton(Glyph.Pause, stringResource(R.string.timer_pause), onClick = onPause, size = IconButtonSize.Medium, style = IconStyle.Glass, selected = true)
            } else {
                IconButton(Glyph.Play, stringResource(R.string.timer_resume), onClick = onResume, size = IconButtonSize.Medium, style = IconStyle.Glass, selected = true, enabled = canResume)
            }
        }
    }
}
