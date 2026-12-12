package com.diy.homeview.nav

import android.os.SystemClock
import com.diy.homeview.ui.display.LocalPrivacy
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.screens.calendar.CalendarScreen
import com.diy.homeview.screens.faces.FacesHost
import com.diy.homeview.screens.homescreen.HomeAppId
import com.diy.homeview.screens.homescreen.HomeScreen
import com.diy.homeview.screens.nowplaying.NowPlayingScreen
import com.diy.homeview.edition.Edition
import com.diy.homeview.screens.settings.SettingsScreen
import com.diy.homeview.screens.timer.TimerPill
import com.diy.homeview.screens.timer.TimerScreen
import com.diy.homeview.screens.weather.WeatherScreen
import com.diy.homeview.ui.display.TouchClock
import com.diy.homeview.ui.kit.HomeIndicator
import com.diy.homeview.ui.kit.LocalSceneLayer
import com.diy.homeview.ui.kit.SceneLayer
import com.diy.homeview.ui.kit.rememberHaptics
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.HvSpace
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class Destination { Faces, HomeScreen, NowPlaying, Calendar, Weather, Timer, Rides, Settings }

/** Saves the navigation path as destination names (unknown names are dropped, the face is always first). */
private val DestinationsSaver = androidx.compose.runtime.saveable.listSaver<List<Destination>, String>(
    save = { path -> path.map { it.name } },
    restore = { names ->
        val path = names.mapNotNull { name -> Destination.entries.firstOrNull { it.name == name } }
        if (path.firstOrNull() == Destination.Faces) path else listOf(Destination.Faces)
    },
)

private const val IdleReturnMillis = 60_000L

/** A screen that has fully left is drawn at this scale. */
private const val GoneScale = HvMotion.screenScale

/** The screen under the top one sits at this scale (not in lite mode) and fades as the top one arrives. */
private const val UnderScale = HvMotion.underScreenScale

/** The edge swipes: the screen follows the finger for this share of the screen size, then is "gone". */
private const val DragTravelShare = 0.6f

/** Releasing past this share of the size (or faster than [FlingDpPerSecond]) finishes the swipe. */
private const val CommitShare = 0.25f
private const val FlingDpPerSecond = 800

/** The left edge zone for the back swipe. Android's own back gesture lives here too and also goes back one step. */
private val EdgeZone = 24.dp

/**
 * The swipe-up zone: from 24 dp to 150 dp above the bottom edge. The very bottom edge belongs to Android's own
 * "go home" gesture (it would put the whole app in the background), so the swipe has to start above it.
 */
private val HomeZoneBottom = 24.dp
private val HomeZoneTop = HvLayout.backBand

/**
 * Face = home base. Tap the face for the home screen, then an app. Shortcuts skip the home screen: the Info
 * face's mini player opens Now Playing, the Home face's clock tile opens the Home app and its camera tile opens
 * the camera.
 *
 * One set of gestures everywhere (no visible back buttons):
 * - Swipe up from just above the bottom edge (or tap the pill), swipe right from the left edge, or the system
 *   back: one step back, to wherever you came from. The home screen is reached by tapping the face.
 * - 60 seconds without a touch: back to the face, animated (unless Now Playing is locked, see ScreenLock).
 * A running timer shows as a pill at the top of every screen.
 *
 * Motion: a single spring value `leave` (0 = the top screen at rest, 1 = gone) drives every change. A screen opens
 * growing from where you tapped; the one under it shrinks and dims. An edge swipe moves the screen with your
 * finger and, on release, finishes or returns with the finger's speed. Touching during the release grabs it again,
 * and a back during an opening reverses it from where it is.
 */
/**
 * Over the lock screen these open without the PIN (D16). Now Playing too since 2026-12-07 (Neresh: skip, play and pause
 * and the artwork while locked, like Android's own lock screen); it then hides the lyrics and the queue.
 */
private val OpenWhenLocked = setOf(Destination.Faces, Destination.HomeScreen, Destination.NowPlaying)

/** The screens with an upright layout (D17): all of them since 2026-11-24. A new screen without one is left out. */
private val UprightReady = Destination.entries.toSet()

@Composable
fun AppRoot(
    modifier: Modifier = Modifier,
    touchClock: TouchClock = remember { TouchClock() },
    /** Told whether the screen shown has an upright layout (D17): the faces and the home screen do, the apps not yet. */
    onUprightAllowed: (Boolean) -> Unit = {},
    /** Charging started: close any open app and show the clock face. */
    clockCall: ClockCall = remember { ClockCall() },
) {
    val lite = !LocalAppSettings.current.blurEnabled
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    // The path taken so far, and where each screen was opened from. The last item is the screen being shown.
    // The path is saved, so a recreation (theme, language, the process being restored) lands on the same screen.
    var stack by rememberSaveable(stateSaver = DestinationsSaver) { mutableStateOf(listOf(Destination.Faces)) }
    var origins by remember { mutableStateOf(List(stack.size) { Offset.Unspecified }) }
    var lastTouch by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var lastDown by remember { mutableStateOf(Offset.Unspecified) }
    val destination = stack.last()
    val screenLock = remember { ScreenLock() }

    val leave = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    var viaGesture by remember { mutableStateOf(false) }
    /** The swipe that moves the screen: true = up from the bottom edge, false = right from the left edge. */
    var gestureUp by remember { mutableStateOf(true) }
    var animating by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    /** A finger is down in an edge zone: the screen underneath is already built so the swipe starts without a hitch. */
    var armed by remember { mutableStateOf(false) }
    var heightPx by remember { mutableFloatStateOf(1f) }
    var widthPx by remember { mutableFloatStateOf(1f) }

    val travel = { (if (gestureUp) heightPx else widthPx) * DragTravelShare }
    val leaveNow = { if (dragging) (dragPx / travel()).coerceIn(0f, 1f) else leave.value }

    val open = { target: Destination ->
        if (!animating && !dragging && target != destination) {
            animating = true
            closing = false
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                leave.snapTo(1f)
                viaGesture = false
                stack = stack + target
                origins = origins + lastDown
                // Let the frame that builds the new screen go by first, so the spring does not lose time to it.
                withFrameNanos { }
                leave.animateTo(0f, HvMotion.nav(lite))
                animating = false
            }
        }
    }
    val back = {
        // Allowed while a screen is still opening: the animation reverses from where it is. Not while one is
        // already closing or while a swipe is being finished.
        if (stack.size > 1 && !dragging && !(animating && (closing || viaGesture))) {
            animating = true
            closing = true
            scope.launch {
                viaGesture = false
                // The screen underneath is built in the next frame; start moving after it.
                withFrameNanos { }
                leave.animateTo(1f, HvMotion.nav(lite))
                haptics.confirm()
                stack = stack.dropLast(1)
                origins = origins.dropLast(1)
                leave.snapTo(0f)
                animating = false
                closing = false
            }
        }
    }
    /** Idle timeout: the top screen leaves and the face is shown, with the same motion as every other close. */
    val goToFace = {
        if (stack.size > 1 && !animating && !dragging) {
            animating = true
            closing = true
            // Only the top screen and the face are needed for the animation.
            val top = stack.last()
            val topOrigin = origins.last()
            stack = listOf(Destination.Faces, top)
            origins = listOf(Offset.Unspecified, topOrigin)
            scope.launch {
                viaGesture = false
                withFrameNanos { }
                leave.animateTo(1f, HvMotion.nav(lite))
                stack = listOf(Destination.Faces)
                origins = listOf(Offset.Unspecified)
                leave.snapTo(0f)
                animating = false
                closing = false
            }
        }
        Unit
    }

    BackHandler(enabled = stack.size > 1, onBack = back)

    val uprightAllowed = destination in UprightReady
    val canvas = com.diy.homeview.ui.canvas.LocalCanvas.current
    val timerOn = com.diy.homeview.data.LocalAppData.current.timers.timers.collectAsState().value.isNotEmpty()
    LaunchedEffect(uprightAllowed) { onUprightAllowed(uprightAllowed) }

    // Private mode (D16): over the lock screen only the faces and the home screen open freely; every app asks for the
    // unlock first. When the phone locks, any open app closes at once, so it is never shown to the next person.
    val privacy = LocalPrivacy.current
    val openPrivate = { target: Destination ->
        if (target in OpenWhenLocked) open(target) else privacy.whenUnlocked { open(target) }
    }
    LaunchedEffect(privacy.locked) {
        if (privacy.locked && stack.any { it !in OpenWhenLocked }) {
            stack = listOf(Destination.Faces)
            origins = listOf(Offset.Unspecified)
            leave.snapTo(0f)
            animating = false
            closing = false
        }
    }

    // Charging started (ClockCall): back to the face. On screen the open app closes like any other close; when the app
    // was away it jumps there at once, behind the charging hello's black.
    val clockAskedBefore = remember { clockCall.count }
    LaunchedEffect(clockCall.count) {
        if (clockCall.count == clockAskedBefore) return@LaunchedEffect
        // Never in the middle of a move: a swipe being finished or a screen opening would still act on the old path.
        snapshotFlow { animating || dragging || armed }.first { !it }
        if (stack.size <= 1) return@LaunchedEffect
        if (clockCall.animate) {
            goToFace()
        } else {
            stack = listOf(Destination.Faces)
            origins = listOf(Offset.Unspecified)
        }
    }

    // Coming back to the front counts as a touch: Ride Home's refresh sends HomeView to the background while it
    // reads Uber and PickMe, and the results should still be on screen when it returns.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                lastTouch = SystemClock.elapsedRealtime()
                touchClock.touch()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Tells Standby whether the face is the screen shown (it only starts from the face).
    SideEffect { touchClock.onFace = destination == Destination.Faces }

    // The lock never outlives Now Playing: leaving it by any route (back, swipe, idle) clears it.
    LaunchedEffect(destination) { if (destination != Destination.NowPlaying) screenLock.locked = false }

    // Idle timeout: back to the face after 60 s without a touch.
    LaunchedEffect(destination) {
        if (destination != Destination.Faces) {
            lastTouch = SystemClock.elapsedRealtime()
            while (true) {
                delay(1000)
                // The lock keeps Now Playing up (lyrics, album art) instead of going back to the face.
                val held = screenLock.locked && destination == Destination.NowPlaying
                if (!held && SystemClock.elapsedRealtime() - lastTouch > IdleReturnMillis) goToFace()
            }
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged {
                heightPx = it.height.toFloat()
                widthPx = it.width.toFloat()
            }
            // Watches every touch without consuming it: resets the idle timer and remembers where a tap landed,
            // which is where the next screen grows from.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    lastTouch = SystemClock.elapsedRealtime()
                    touchClock.touch()
                    lastDown = down.position
                }
            }
            // Edge swipes: up from the bottom edge goes home, right from the left edge goes back. The screen
            // follows the finger.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (stack.size <= 1) return@awaitEachGesture
                    val grabbing = animating && viaGesture
                    val edge = EdgeZone.toPx()
                    val fromBottom = down.position.y < size.height - HomeZoneBottom.toPx() &&
                        down.position.y > size.height - HomeZoneTop.toPx()
                    val fromLeft = down.position.x < edge
                    if (!grabbing && (animating || !(fromBottom || fromLeft))) return@awaitEachGesture

                    val up = if (grabbing) gestureUp else fromBottom
                    val extent = if (up) size.height.toFloat() else size.width.toFloat()
                    val full = extent * DragTravelShare
                    val baseTravel = if (grabbing) leave.value * full else 0f
                    if (grabbing) {
                        // Catch the screen where it is: stop the release animation and carry on dragging from here.
                        dragPx = baseTravel
                        dragging = true
                        animating = false
                        scope.launch { leave.stop() }
                    } else {
                        gestureUp = up
                        // Build the screen underneath now, before the finger moves.
                        armed = true
                    }
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var started = grabbing
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val moved = if (up) down.position.y - change.position.y else change.position.x - down.position.x
                        if (!started && moved > viewConfiguration.touchSlop) {
                            started = true
                            dragging = true
                            viaGesture = true
                        }
                        if (started) {
                            dragPx = (baseTravel + moved).coerceAtLeast(0f)
                            change.consume()
                        }
                    }
                    armed = false
                    if (!started) return@awaitEachGesture // just a touch on the edge

                    val velocity = tracker.calculateVelocity()
                    val along = if (up) -velocity.y else velocity.x // pixels per second, positive = the closing way
                    val fraction = (dragPx / full).coerceIn(0f, 1f)
                    val commit = dragPx > CommitShare * extent || along > FlingDpPerSecond.dp.toPx()
                    animating = true
                    closing = commit
                    scope.launch {
                        leave.snapTo(fraction)
                        dragging = false
                        if (commit) {
                            leave.animateTo(1f, HvMotion.nav(lite), initialVelocity = along / full)
                            haptics.confirm()
                            stack = stack.dropLast(1)
                            origins = origins.dropLast(1)
                            leave.snapTo(0f)
                        } else {
                            leave.animateTo(0f, HvMotion.nav(lite), initialVelocity = along / full)
                        }
                        viaGesture = false
                        animating = false
                        closing = false
                    }
                }
            },
    ) {
        // While something moves, the screen underneath is drawn too. At rest only the top screen exists, so a
        // hidden face is never drawn behind an opaque app.
        val transitioning = animating || dragging || armed
        val first = if (transitioning && stack.size > 1) stack.size - 2 else stack.size - 1
        for (index in first until stack.size) {
            key(stack[index], index) {
                val isTop = index == stack.size - 1
                val origin = origins.getOrNull(index) ?: Offset.Unspecified
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Fades are applied to each drawing, not through a full-screen offscreen layer per screen
                            // (two extra full-screen GPU passes on every frame of an open or close on the S23).
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val l = leaveNow()
                            if (isTop) {
                                val s = 1f - (1f - GoneScale) * l
                                scaleX = s
                                scaleY = s
                                alpha = 1f - l
                                if (viaGesture) {
                                    if (gestureUp) translationY = -l * travel() else translationX = l * travel()
                                } else if (origin != Offset.Unspecified && size.width > 0f) {
                                    transformOrigin = TransformOrigin(
                                        (origin.x / size.width).coerceIn(0f, 1f),
                                        (origin.y / size.height).coerceIn(0f, 1f),
                                    )
                                }
                            } else {
                                // Pages are see-through over the shared backdrop, so the screen underneath gives way as
                                // the top one arrives (and comes back as it leaves): the two layouts never overlap.
                                alpha = l
                                if (!lite) {
                                    val s = UnderScale + (1f - UnderScale) * l
                                    scaleX = s
                                    scaleY = s
                                }
                            }
                        },
                ) {
                    // This screen's background goes to the shared backdrop: fully there when under the top screen,
                    // fading with the top screen as it opens or closes (read while drawing).
                    val sceneLayer = remember(index, isTop) {
                        SceneLayer(index) { if (isTop) 1f - leaveNow() else 1f }
                    }
                    // Upright without a camera hole, a running timer's pill sits at the top centre: the screen's content
                    // starts under it. With a hole the pill wraps round it instead, beside the hole, and needs no room.
                    val target = stack[index]
                    val reserve = if (
                        canvas.isPortrait && canvas.cutout == 0.dp && timerOn &&
                        target != Destination.Faces && target != Destination.Timer
                    ) {
                        com.diy.homeview.screens.timer.TimerPillRoom
                    } else {
                        0.dp
                    }
                    CompositionLocalProvider(
                        LocalScreenLock provides screenLock,
                        LocalSceneLayer provides sceneLayer,
                        com.diy.homeview.ui.canvas.LocalCanvas provides canvas.copy(topReserve = reserve),
                    ) {
                        Screen(target, openPrivate, back, clockCall)
                    }
                    if (!isTop) {
                        // Keeps taps from reaching the screen underneath (it fades away instead of being dimmed: its
                        // background is the shared backdrop's, so a dark veil here would show as a frame).
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) { detectTapGestures { } },
                        )
                    }
                }
            }
        }

        // The hint for swipe up (back): on every screen except the face. Tapping it also goes back.
        AnimatedVisibility(
            visible = destination != Destination.Faces,
            enter = fadeIn(HvMotion.effect(lite)),
            exit = fadeOut(HvMotion.effect(lite)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = HvSpace.s12),
        ) {
            HomeIndicator(onClick = { back() })
        }

        // A running timer stays visible everywhere except in the Timer app itself.
        if (destination != Destination.Timer) {
            val faces = com.diy.homeview.screens.faces.FaceId.entries
            val face = if (destination == Destination.Faces) faces[LocalAppSettings.current.faceIndex.coerceIn(0, faces.lastIndex)] else null
            TimerPill(onFace = face)
        }
    }
}

@Composable
private fun Screen(target: Destination, open: (Destination) -> Unit, back: () -> Unit, clockCall: ClockCall) {
    // `open` ignores a request while a screen is already moving, so a double tap cannot stack two screens.
    when (target) {
        Destination.Faces -> FacesHost(
            clockCall = clockCall,
            onOpenHomeScreen = { open(Destination.HomeScreen) },
            onOpenNowPlaying = { open(Destination.NowPlaying) },
            onOpenWeather = { open(Destination.Weather) },
            onOpenCalendar = { open(Destination.Calendar) },
        )
        Destination.HomeScreen -> HomeScreen(
            onOpenApp = { app ->
                open(
                    when (app) {
                        HomeAppId.NowPlaying -> Destination.NowPlaying
                        HomeAppId.Calendar -> Destination.Calendar
                        HomeAppId.Weather -> Destination.Weather
                        HomeAppId.Timer -> Destination.Timer
                        HomeAppId.Rides -> Destination.Rides
                        HomeAppId.Settings -> Destination.Settings
                    },
                )
            },
        )
        Destination.NowPlaying -> NowPlayingScreen()
        Destination.Calendar -> CalendarScreen()
        Destination.Weather -> WeatherScreen()
        Destination.Timer -> TimerScreen()
        Destination.Rides -> Edition.RidesScreen()
        Destination.Settings -> SettingsScreen()
    }
}
