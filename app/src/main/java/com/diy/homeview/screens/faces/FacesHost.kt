package com.diy.homeview.screens.faces

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.CompositionLocalProvider
import com.diy.homeview.ui.kit.OverlayHost
import com.diy.homeview.ui.kit.LocalSceneLayer
import com.diy.homeview.ui.kit.SceneLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.ui.graphics.graphicsLayer
import com.diy.homeview.ui.kit.rememberHaptics
import com.diy.homeview.ui.kit.rememberMinuteMillis
import com.diy.homeview.ui.display.DisplayMode
import com.diy.homeview.ui.display.LocalDisplayState
import com.diy.homeview.ui.theme.HvMotion
import kotlin.math.absoluteValue
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.kit.rememberNowMillis
import com.diy.homeview.ui.theme.HvDimens
import kotlinx.coroutines.launch

/**
 * The idle screen. Swipe left or right to change face. Long-press anywhere to open the face picker.
 * The chosen face and each face's colour variant are remembered across restarts.
 */
@Composable
fun FacesHost(
    modifier: Modifier = Modifier,
    /** Tap on the face (not on a button in it): opens the home screen. */
    onOpenHomeScreen: () -> Unit = {},
    /** Tap on the Now Playing tile of the Home face. */
    onOpenNowPlaying: () -> Unit = {},
    /** Tap on the weather / Up Next card beside the clock. */
    onOpenWeather: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    /** Charging started: close the picker and turn to the Clock face. */
    clockCall: com.diy.homeview.nav.ClockCall = remember { com.diy.homeview.nav.ClockCall() },
) {
    val settings = LocalAppSettings.current
    val faces = FaceId.entries
    val pagerState = rememberPagerState(initialPage = settings.faceIndex.coerceIn(0, faces.lastIndex)) { faces.size }
    val scope = rememberCoroutineScope()
    // Under Standby the face is hidden behind black, so it ticks once a minute instead of redrawing every frame.
    val standby = LocalDisplayState.current.mode == DisplayMode.Standby
    // The Home face has no seconds hand, so while it is the face on screen (and not mid-swipe) the time only needs
    // to change once a minute: nothing redraws in between.
    val onHomeFace = faces[pagerState.currentPage] == FaceId.HomeModular && !pagerState.isScrollInProgress
    // While the picker or editor is fully open the faces are hidden behind it, so nothing needs to tick every frame.
    var covered by remember { mutableStateOf(false) }
    // A clock style without a second hand (Digital, Stacked, Shape, Outline) only changes once a minute: it gets minute
    // time too, so it is not redrawn 30 times a second for nothing (Phase 5).
    val clockTicks = ClockVariant.style(settings.variantOf(FaceId.Clock.ordinal)).hasSecondHand
    val now = if (standby || onHomeFace || covered || !clockTicks) rememberMinuteMillis() else rememberNowMillis(live = true)
    // The Home face has no seconds hand, so it always gets minute time, even while it is only built next to the Clock face
    // (otherwise its clock tile would redraw every frame for nothing).
    val minuteNow = rememberMinuteMillis()
    var showPicker by remember { mutableStateOf(false) }
    var showClockEditor by remember { mutableStateOf(false) }
    // Picker and editor are one overlay that swaps its content, so two heavy screens never animate together.
    val overlayOpen = showPicker || showClockEditor
    val editorShown = remember { booleanArrayOf(false) }
    if (overlayOpen) editorShown[0] = showClockEditor
    val thumbCache = remember { FaceThumbCache() }

    val lite = !settings.blurEnabled
    val haptics = rememberHaptics()

    // Charging started while the faces were already built: close the picker or editor and turn to the Clock face.
    // (Built after the ask, they already start on it: HomeViewRoot picks the Clock face before asking.)
    val clockAskedBefore = remember { clockCall.count }
    LaunchedEffect(clockCall.count) {
        if (clockCall.count == clockAskedBefore) return@LaunchedEffect
        showPicker = false
        showClockEditor = false
        val clock = FaceId.Clock.ordinal
        if (pagerState.currentPage != clock) {
            if (clockCall.animate) pagerState.animateScrollToPage(clock, animationSpec = HvMotion.nav(lite)) else pagerState.scrollToPage(clock)
        }
    }

    LaunchedEffect(pagerState) {
        var first = true
        snapshotFlow { pagerState.settledPage }.collect {
            settings.updateFaceIndex(it)
            // A light tick each time a face settles into place (not for the face shown at start).
            if (!first) haptics.tick()
            first = false
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // A long-press in the top-left corner is the developer panel gesture, not the face picker.
                val corner = HvDimens.hotCorner.toPx()
                detectTapGestures(
                    onTap = { onOpenHomeScreen() },
                    onLongPress = { at ->
                        if (at.x > corner || at.y > corner) {
                            haptics.longPress()
                            showPicker = true
                        }
                    },
                )
            },
    ) {
        HorizontalPager(
            state = pagerState,
            // The overlay is solid: once it has fully arrived the faces are not drawn at all until it starts to close. No blur
            // under it (a full-screen blur of a whole face for the few frames it can be seen costs more than it shows).
            modifier = Modifier.fillMaxSize().then(if (covered) Modifier.graphicsLayer { alpha = 0f } else Modifier),
            // The neighbouring face stays built, so a swipe does not have to build its wallpaper and glass layers from scratch.
            beyondViewportPageCount = 1,
            // The snap after a release uses the shared screen spring, not the pager's default.
            flingBehavior = PagerDefaults.flingBehavior(state = pagerState, snapAnimationSpec = HvMotion.nav(lite)),
        ) { page ->
            val face = faces[page]
            // clipToBounds keeps a face from drawing onto its neighbour while pages slide past each other.
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer {
                        // Depth: a page that is leaving or arriving sits slightly back and dimmer. Read while
                        // drawing only, so nothing recomposes during the swipe.
                        val away = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .absoluteValue.coerceIn(0f, 1f)
                        val s = 1f - HvMotion.pageAwayShrink * away
                        scaleX = s
                        scaleY = s
                        alpha = 1f - HvMotion.pageAwayDim * away
                        // The dim is applied to each drawing directly, not through a full-screen offscreen layer per page:
                        // that layer cost two extra full-screen GPU passes on every frame of a swipe (S23: GPU ~11 ms/frame).
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    },
            ) {
                // Each face hands its background to the shared backdrop at the page's visibility, so a swipe
                // crossfades the two faces' backgrounds with the finger.
                val parent = LocalSceneLayer.current
                val pageLayer = remember(parent, page) {
                    SceneLayer(parent.depth) {
                        val away = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                        parent.visibility() * (1f - away).coerceIn(0f, 1f)
                    }
                }
                CompositionLocalProvider(LocalSceneLayer provides pageLayer) {
                FaceContent(
                    face,
                    settings.variantOf(face.ordinal),
                    if (face == FaceId.HomeModular) minuteNow else now,
                    onOpenNowPlaying = onOpenNowPlaying,
                    widgets = settings.faceWidgetsMode,
                    onOpenWeather = onOpenWeather,
                    onOpenCalendar = onOpenCalendar,
                )
                }
            }
        }

        OverlayHost(visible = overlayOpen, onFullyOpen = { covered = it }) {
            CompositionLocalProvider(LocalFaceThumbCache provides thumbCache) {
                if (editorShown[0]) {
                    ClockEditor(
                        onDone = { showClockEditor = false },
                        // Customised a clock that is not on screen yet: one button puts it there.
                        onUseFace = if (pagerState.currentPage != FaceId.Clock.ordinal) ({
                            scope.launch { pagerState.scrollToPage(FaceId.Clock.ordinal) }
                            showClockEditor = false
                        }) else null,
                    )
                } else {
                    FacePicker(
                        selectedFace = pagerState.currentPage,
                        onEditClock = { showPicker = false; showClockEditor = true },
                        onSelect = { face, variant ->
                            if (face == FaceId.Clock) {
                                settings.updateClockStyle(variant)
                            } else {
                                settings.updateVariant(face.ordinal, variant)
                            }
                            // Jump to the face now, while the picker covers the screen. The picker stays open (Done closes it), so
                            // the Customise button under a chosen Clock style is seen right when the style is picked.
                            scope.launch { pagerState.scrollToPage(face.ordinal) }
                        },
                        onClose = { showPicker = false },
                    )
                }
            }
        }
    }
}
