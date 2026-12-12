package com.diy.homeview.screens.nowplaying

import androidx.compose.foundation.background
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.basicMarquee
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diy.homeview.data.media.NowPlayingState
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphButton
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.HvSlider
import com.diy.homeview.ui.kit.Scrubber
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.R
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled

/** The top-right pill's height; the clock on the left lines up with it. */
internal val NowPlayingPillHeight = 72.dp

/** Upright semibold capitals for the song title. */
val NowPlayingTitleStyle = HvType.title1

/** The artist: normal case, upright. Drawn in the scene's secondary ink (roles.inkSecondary) at the call site. */
val NowPlayingArtistStyle = HvType.headline.copy(fontWeight = FontWeight(400))

/**
 * Main Now Playing view (landscape). The artwork (560 dp) and a liquid-glass panel holding the title and artist,
 * progress bar and controls sit side by side as one centred group, vertically centred: on the tablet the art starts
 * at the 48 dp margin as before; on a wide phone the group stays together in the middle instead of drifting apart.
 * The output pill sits in the top right corner. A podcast episode swaps previous/next for skip 15 / 30 and shows
 * a speed button. All icons are our own rounded glyphs (see HvIcons).
 */
@Composable
fun NowPlayingMain(
    state: NowPlayingState,
    position: () -> Long,
    actions: NpActions,
    hasLyrics: Boolean,
    modifier: Modifier = Modifier,
    /** false over the lock screen: the queue button is left out. */
    showQueue: Boolean = true,
) {
    val canvas = LocalCanvas.current
    val wide = canvas.isWide
    val panel = @Composable { panelModifier: Modifier ->
        GlassTile(panelModifier, shape = RoundedCornerShape(HvRadius.tile), liquid = true) {
            Column(
                Modifier.padding(PanelPadding),
                verticalArrangement = Arrangement.spacedBy(HvSpace.s32),
            ) {
                TitleRow(state, actions)
                Scrubber(position, state.durationMs, actions.onSeek)
                ControlsRow(state, hasLyrics, showQueue, actions)
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        if (canvas.isPortrait) {
            // Upright: the artwork over the panel, both the full width between the margins (the output pill is at
            // the top, the lock button at the bottom).
            val width = canvas.width - canvas.side(HvDimens.contentMargin) * 2
            Column(
                Modifier.align(Alignment.Center).width(width),
                verticalArrangement = Arrangement.spacedBy(HvSpace.s48),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ArtworkImage(state, Modifier.size(width).staggerIn(0))
                panel(Modifier.fillMaxWidth().staggerIn(1))
            }
        } else {
            Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(if (wide) WideGap else TabletGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(state, Modifier.size(ArtSize).staggerIn(0))
                panel(Modifier.width(if (wide) WidePanelWidth else TabletPanelWidth).staggerIn(1))
            }
        }

        ControlsMenu(
            state, actions,
            Modifier.align(Alignment.TopEnd).padding(end = HvDimens.contentMargin, top = canvas.top(HvDimens.contentMargin)),
        )
    }
}

private val ArtSize = 560.dp
private val PanelPadding = HvSpace.s32

/** Tablet: 560 art + 64 gap + 560 panel = 1184, so the art keeps its place at the 48 dp margin. */
private val TabletGap = HvSpace.s64
private val TabletPanelWidth = 560.dp

/** Wide phone: 560 art + 80 gap + 640 panel = 1280, centred. */
private val WideGap = 80.dp
private val WidePanelWidth = 640.dp

/** The round side buttons (ambient, lyrics, queue, speed). */
private val SideButtonSize = 56.dp

/** Previous / next and the podcast skip buttons. */
private val TransportButtonSize = 64.dp
private val PlayButtonSize = 96.dp

/** Between previous, play and next: a little wider than 32 so the three read as one group with air. */
private val TransportGap = 36.dp

/** Title to artist: tight, between the 4 and 8 steps. */
private val TitleArtistGap = 6.dp

/** Width of the soft fade at each end of a scrolling title. */
private val TitleFade = 20.dp

// The output pill and its volume slider.
private val PillHeight = NowPlayingPillHeight
private val PillButtonSize = 52.dp
/** One size for every icon in the menu (Neresh: they looked uneven), close to the clock's digits beside it. */
private val PillGlyphSize = 42.dp

private val PillButtonGap = 16.dp
private val VolumeWidth = 320.dp
private val VolumeHeight = 64.dp
private val VolumeInset = 28.dp

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun TitleRow(state: NowPlayingState, actions: NpActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // One line always, so the card keeps the same height for short and long names. A long title scrolls
            // twice when the track starts and then rests (no endless animation, no battery cost).
            key(state.id) {
                // Soft fades at both ends instead of a hard cut. The box reaches TitleFade into the panel padding on
                // the left and the text starts after it, so at rest the first letter lines up with the artist and is
                // never dimmed; a short title never reaches the right fade.
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val extra = TitleFade.roundToPx()
                            val p = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
                            layout((p.width - extra).coerceAtLeast(0), p.height) { p.place(-extra, 0) }
                        }
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val f = TitleFade.toPx() / size.width
                            drawRect(
                                Brush.horizontalGradient(
                                    0f to Color.Transparent, f to Color.Black,
                                    1f - f to Color.Black, 1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        .basicMarquee(iterations = 2, initialDelayMillis = 1500, repeatDelayMillis = 2000),
                ) {
                    Text(
                        state.title.uppercase(),
                        style = NowPlayingTitleStyle,
                        maxLines = 1,
                        modifier = Modifier.padding(start = TitleFade, end = TitleFade),
                    )
                }
            }
            Spacer(Modifier.height(TitleArtistGap))
            Text(state.artist, style = NowPlayingArtistStyle, color = LocalRoles.current.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ControlsRow(state: NowPlayingState, hasLyrics: Boolean, showQueue: Boolean, actions: NpActions) {
    val roles = LocalRoles.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left slot: speed for podcasts, lyrics for songs (hidden if the song has no lyrics).
        when {
            state.isEpisode -> SpeedButton()
            hasLyrics -> GlyphButton(Glyph.Quote, stringResource(R.string.np_lyrics), actions.onShowLyrics, size = SideButtonSize, tint = roles.inkSecondary)
            else -> Spacer(Modifier.size(SideButtonSize))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(TransportGap), verticalAlignment = Alignment.CenterVertically) {
            if (state.isEpisode) {
                SkipButton(seconds = 15, forward = false) { actions.onSkip(-15_000) }
            } else {
                GlyphButton(Glyph.Previous, stringResource(R.string.np_previous), actions.onPrevious, size = TransportButtonSize)
            }
            GlyphButton(
                if (state.isPlaying) Glyph.Pause else Glyph.Play,
                stringResource(if (state.isPlaying) R.string.np_pause else R.string.np_play),
                actions.onTogglePlay,
                size = PlayButtonSize,
            )
            if (state.isEpisode) {
                SkipButton(seconds = 30, forward = true) { actions.onSkip(30_000) }
            } else {
                GlyphButton(Glyph.Next, stringResource(R.string.np_next), actions.onNext, size = TransportButtonSize)
            }
        }

        if (showQueue) {
            GlyphButton(Glyph.Queue, stringResource(R.string.np_queue), actions.onQueue, size = SideButtonSize, tint = roles.inkSecondary)
        } else {
            Spacer(Modifier.size(SideButtonSize))
        }
    }
}


/** Skip back / forward for podcasts: a circular arrow with the number of seconds on it. */
@Composable
private fun SkipButton(seconds: Int, forward: Boolean, onClick: () -> Unit) {
    val description = pluralStringResource(if (forward) R.plurals.np_skip_forward else R.plurals.np_skip_back, seconds, seconds)
    Box(
        Modifier.size(TransportButtonSize).pressScale(onClick = onClick, description = description),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(if (forward) Glyph.Forward else Glyph.Back, size = TransportButtonSize)
        Text(
            seconds.toString(),
            style = HvType.caption.copy(fontWeight = FontWeight.Bold, color = LocalRoles.current.inkPrimary),
            modifier = Modifier.padding(top = HvSpace.s4),
        )
    }
}

/** Spotify's web API cannot change podcast speed, so this button is shown for the look but is disabled. */
@Composable
private fun SpeedButton() {
    val description = stringResource(R.string.np_speed_unavailable)
    Box(
        Modifier
            .size(SideButtonSize)
            .semantics { contentDescription = description; disabled() }
            .alpha(0.5f)
            .background(LocalRoles.current.fillSubtle, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.np_speed_1x), style = HvType.label)
    }
}

/**
 * The controls menu, top right (Neresh, 2026-12-07): folded it is one round glass button with three dots. Tapped, it
 * grows to the left on a spring into ambient view, the stay-on lock, the clock, volume and output, each button popping in
 * just after the one beside it; the dots turn into a close button that folds it back. Volume opens a slider underneath.
 */
@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
private fun ControlsMenu(state: NowPlayingState, actions: NpActions, modifier: Modifier = Modifier) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showVolume by remember { mutableStateOf(false) }
    val settings = com.diy.homeview.dev.LocalAppSettings.current
    val lock = com.diy.homeview.nav.LocalScreenLock.current
    val haptics = com.diy.homeview.ui.kit.rememberHaptics()
    androidx.compose.runtime.LaunchedEffect(open) { if (!open) showVolume = false }

    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
        GlassTile(shape = HvRadius.full) {
            Row(
                Modifier.height(PillHeight).padding(horizontal = MenuInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = open,
                    enter = androidx.compose.animation.expandHorizontally(MenuSizeSpring, expandFrom = Alignment.End) +
                        androidx.compose.animation.fadeIn(HvMotion.time(160)),
                    exit = androidx.compose.animation.shrinkHorizontally(MenuSizeSpring, shrinkTowards = Alignment.End) +
                        androidx.compose.animation.fadeOut(HvMotion.time(140)),
                ) {
                    val items: List<@Composable () -> Unit> = listOf(
                        {
                            GlyphButton(
                                Glyph.Ambient, stringResource(R.string.np_ambient_view),
                                { open = false; actions.onShowAmbient() },
                                size = PillButtonSize, glyphSize = PillGlyphSize,
                            )
                        },
                        {
                            MenuToggle(
                                if (lock.locked) Glyph.LockClosed else Glyph.LockOpen,
                                stringResource(if (lock.locked) R.string.np_unlock else R.string.np_lock),
                                on = lock.locked,
                                // The lock fills with the artwork's colour, like the round lock button.
                                onColor = state.colors.vibrant.copy(alpha = 0.85f),
                                onClick = { haptics.confirm(); lock.locked = !lock.locked },
                            )
                        },
                        {
                            MenuToggle(
                                Glyph.Clock,
                                stringResource(if (settings.npClock) R.string.np_clock_hide else R.string.np_clock_show),
                                on = settings.npClock,
                                onColor = LocalRoles.current.inkPrimary.copy(alpha = 0.22f),
                                onClick = { settings.updateNpClock(!settings.npClock) },
                            )
                        },
                        { GlyphButton(Glyph.Speaker, stringResource(R.string.np_volume), { showVolume = !showVolume }, size = PillButtonSize, glyphSize = PillGlyphSize) },
                        { GlyphButton(Glyph.Output, stringResource(R.string.np_output_device), actions.onDevices, size = PillButtonSize, glyphSize = PillGlyphSize) },
                    )
                    Row(
                        Modifier.padding(end = PillButtonGap),
                        horizontalArrangement = Arrangement.spacedBy(PillButtonGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEachIndexed { index, item ->
                            // The button next to the dots arrives first, the far one last: a ripple out from the dots.
                            val order = items.lastIndex - index
                            Box(
                                Modifier.animateEnterExit(
                                    enter = androidx.compose.animation.fadeIn(HvMotion.time(200, delayMillis = order * MenuStaggerMillis)) +
                                        androidx.compose.animation.scaleIn(MenuItemSpring, initialScale = 0.4f),
                                    exit = androidx.compose.animation.fadeOut(HvMotion.time(110)) +
                                        androidx.compose.animation.scaleOut(HvMotion.time(140), targetScale = 0.6f),
                                ),
                            ) { item() }
                        }
                    }
                }
                // The dots, turning into a close button when open.
                Box(
                    Modifier
                        .size(PillButtonSize)
                        .pressScale(
                            onClick = { haptics.tick(); open = !open },
                            description = stringResource(if (open) R.string.np_menu_close else R.string.np_menu_open),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 1f else 0f, MenuItemSpring, label = "menuTurn")
                    // Upright dots at rest; they turn a quarter and shrink away as the cross turns in after them.
                    GlyphIcon(
                        Glyph.More,
                        Modifier.graphicsLayer {
                            rotationZ = 90f + 90f * turn
                            alpha = (1f - turn * 1.6f).coerceIn(0f, 1f)
                            val sc = 1f - 0.4f * turn
                            scaleX = sc
                            scaleY = sc
                        },
                        size = PillGlyphSize,
                    )
                    GlyphIcon(
                        Glyph.Close,
                        Modifier.graphicsLayer {
                            rotationZ = -90f * (1f - turn)
                            alpha = ((turn - 0.35f) * 1.6f).coerceIn(0f, 1f)
                            val sc = 0.6f + 0.4f * turn
                            scaleX = sc
                            scaleY = sc
                        },
                        size = PillGlyphSize,
                    )
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = open && showVolume && state.volumePercent != null,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(MenuSizeSpring, expandFrom = Alignment.Top),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(MenuSizeSpring, shrinkTowards = Alignment.Top),
        ) {
            GlassTile(Modifier.width(VolumeWidth).height(VolumeHeight), shape = HvRadius.full) {
                HvSlider(
                    fraction = { (state.volumePercent ?: 0) / 100f },
                    onCommit = { actions.onVolume((it * 100).roundToInt()) },
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = VolumeInset).fillMaxWidth(),
                )
            }
        }
    }
}

/** A menu button that stays on: when [on], its glyph sits in a filled circle that springs in. */
@Composable
private fun MenuToggle(glyph: Glyph, description: String, on: Boolean, onColor: Color, onClick: () -> Unit) {
    val fill by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, MenuItemSpring, label = "toggleFill")
    Box(
        Modifier
            .size(PillButtonSize)
            .drawBehind {
                if (fill > 0.01f) {
                    drawCircle(onColor, radius = size.minDimension / 2f * fill.coerceIn(0f, 1.1f), alpha = fill.coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        GlyphButton(glyph, description, onClick, size = PillButtonSize, glyphSize = PillGlyphSize)
    }
}

/** 10 + 52 + 10 = 72, the pill's height: folded, the menu is a circle. */
private val MenuInset = 10.dp
private const val MenuStaggerMillis = 35
private val MenuSizeSpring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntSize>(
    dampingRatio = 0.82f,
    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
    visibilityThreshold = androidx.compose.ui.unit.IntSize.VisibilityThreshold,
)
private val MenuItemSpring = androidx.compose.animation.core.spring<Float>(
    dampingRatio = 0.62f,
    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
)
