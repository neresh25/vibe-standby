package com.diy.homeview.screens.home

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.display.DisplayMode
import com.diy.homeview.ui.display.LocalDisplayState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.diy.homeview.data.media.ArtworkColors
import com.diy.homeview.data.media.NowPlayingState
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphButton
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.kit.TileHeaderHeight
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.delay

/**
 * Art, not UI colours: what is drawn on or in place of the album artwork, the same whatever the scene (the fades,
 * the white words on art, the empty-artwork placeholder).
 */
private object NowPlayingArt {
    val fadeTop = Color(0x66000000)
    val fadeBottom = Color(0xD9000000)
    val ink = Color.White
    val inkDim = Color(0xCCFFFFFF)
    /** The look switch's dark bubble. */
    val switchBubble = Color(0x66000000)
    /** Empty artwork: the same placeholder as the home screen's Now Playing widget. */
    val emptyTop = Color(0x26FFFFFF)
    val emptyBottom = Color(0x14FFFFFF)
    val emptyGlyph = Color.White.copy(alpha = 0.55f)
}

/** The empty-artwork placeholder fill (the home screen's Now Playing widget draws the same). */
private fun emptyArtBrush() = Brush.verticalGradient(listOf(NowPlayingArt.emptyTop, NowPlayingArt.emptyBottom))

/** Room kept under the square art (narrow look) for the name, the progress bar and the buttons. */
private val ArtReserve = 210.dp

/** The progress bar: a thin pill. */
private val ProgressHeight = 4.dp
private val ProgressRadius = 2.dp

/**
 * Spotify Now Playing tile for the Home face: album art, title, artist, album, a progress bar and the three
 * playback buttons. Data is the app's shared Spotify repository (no extra polling). A tap on the tile body opens the
 * Now Playing screen; the buttons only control playback. Wide (two columns) puts the art on the left, narrow
 * (one column) stacks the art over the words.
 */
@Composable
fun NowPlayingTile(
    text: Color,
    textDim: Color,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val repo = LocalAppData.current.nowPlaying
    val state by repo.nowPlaying.collectAsState()
    val colors = state?.colors ?: ArtworkColors.Fallback
    // A soft wash of the artwork's colour over the glass, eased when the song changes.
    val tint by animateColorAsState(
        if (state == null) Color.Transparent else lerp(Color.Transparent, colors.dominant, 0.35f),
        label = "npTint",
    )

    val settings = LocalAppSettings.current
    val view = settings.nowPlayingView
    val full = view == 0
    GlassTile(modifier, onClick = onOpen, tint = if (full) tint else Color.Transparent) {
        when (view) {
            0 -> {
                // The artwork fills the whole tile; a dark fade at the top and bottom keeps the white words readable.
                Art(state, colors, Modifier.fillMaxSize())
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to NowPlayingArt.fadeTop,
                            0.3f to Color.Transparent,
                            0.5f to Color.Transparent,
                            1f to NowPlayingArt.fadeBottom,
                        ),
                    ),
                )
                Details(state, NowPlayingArt.ink, NowPlayingArt.inkDim, true, repo, Modifier.fillMaxSize().padding(HvSpace.s24))
            }
            1 -> {
                // The words and buttons on the left use the tile's full height; tall art on the right.
                Row(Modifier.fillMaxSize().padding(HvSpace.s24)) {
                    Details(state, text, textDim, false, repo, Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.width(HvSpace.s16))
                    Art(state, colors, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(HvRadius.inner)))
                }
            }
            else -> {
                // Square art top right; the name, bar and buttons run the full width of the tile under it.
                BoxWithConstraints(Modifier.fillMaxSize().padding(HvSpace.s24)) {
                    val artSize = minOf((maxWidth - HvSpace.s16) / 2, maxHeight - ArtReserve)
                    Art(state, colors, Modifier.align(Alignment.TopEnd).size(artSize).clip(RoundedCornerShape(HvRadius.inner)))
                    Column(Modifier.fillMaxSize()) {
                        TileHeader(Glyph.Note, stringResource(R.string.home_now_playing), Modifier.fillMaxWidth())
                        Details(state, text, textDim, false, repo, Modifier.weight(1f).fillMaxWidth(), showHeader = false, spread = false)
                    }
                }
            }
        }
        // Small switch that cycles the three looks, top right. Taps on it do not open Now Playing.
        val switchLabel = stringResource(R.string.home_change_now_playing_look)
        Box(
            Modifier.align(Alignment.TopEnd).padding(HvSpace.s24).size(TileHeaderHeight)
                .background(NowPlayingArt.switchBubble, CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    settings.updateNowPlayingView((view + 1) % 3)
                }
                .semantics { contentDescription = switchLabel },
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(when (view) { 0 -> Glyph.Queue; 1 -> Glyph.More; else -> Glyph.Grid }, size = 22.dp, tint = NowPlayingArt.ink) }
    }
}

@Composable
private fun Art(state: NowPlayingState?, colors: ArtworkColors, modifier: Modifier) {
    Box(
        modifier
            .background(
                if (state == null) emptyArtBrush()
                else Brush.verticalGradient(listOf(colors.dominant, colors.dark)),
            )
            ,
        contentAlignment = Alignment.Center,
    ) {
        val art = state?.artwork
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            GlyphIcon(Glyph.Note, size = 48.dp, tint = NowPlayingArt.emptyGlyph)
        }
    }
}

@Composable
private fun Details(
    state: NowPlayingState?,
    text: Color,
    textDim: Color,
    onArt: Boolean,
    repo: com.diy.homeview.data.media.NowPlayingRepository,
    modifier: Modifier,
    showHeader: Boolean = true,
    spread: Boolean = !onArt,
) {
    val playing = state?.isPlaying == true
    Column(modifier) {
        if (showHeader) TileHeader(Glyph.Note, stringResource(R.string.home_now_playing), Modifier.fillMaxWidth(), onArt = onArt)
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(bottom = if (spread) 0.dp else HvSpace.s8)) {
            Text(
                state?.title ?: stringResource(R.string.home_nothing_playing),
                style = HvType.headline.copy(color = text),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                state?.artist ?: stringResource(R.string.home_spotify),
                style = HvType.body.copy(color = textDim),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state != null && state.album.isNotBlank()) {
                Text(
                    state.album,
                    style = HvType.body.copy(color = textDim.copy(alpha = 0.7f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (spread) Spacer(Modifier.weight(1f))
        if (state != null) Progress(state, text, textDim)
        Spacer(Modifier.height(HvSpace.s8))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Previous, stringResource(R.string.home_previous), { repo.previous() }, size = 48.dp, tint = text)
            GlyphButton(
                if (playing) Glyph.Pause else Glyph.Play,
                stringResource(if (playing) R.string.home_pause else R.string.home_play),
                { repo.togglePlayPause() },
                size = 56.dp,
                tint = text,
            )
            GlyphButton(Glyph.Next, stringResource(R.string.home_next), { repo.next() }, size = 48.dp, tint = text)
        }
    }
}

/** Thin progress bar with elapsed and total time. Ticks once a second, and only while a song plays. */
@Composable
private fun Progress(state: NowPlayingState, text: Color, textDim: Color) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // Behind Standby's black cover nobody sees the bar, so it does not tick (no redraw, no wake-up).
    val standby = LocalDisplayState.current.mode == DisplayMode.Standby
    LaunchedEffect(state.id, state.isPlaying, state.anchorElapsedMs, standby) {
        now = SystemClock.elapsedRealtime()
        while (state.isPlaying && !standby) {
            delay(1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val pos = state.positionAt(now)
    val frac = if (state.durationMs > 0) (pos.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    Column {
        Box(Modifier.fillMaxWidth().height(ProgressHeight).clip(RoundedCornerShape(ProgressRadius)).background(text.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(text, RoundedCornerShape(ProgressRadius)))
        }
        Row(Modifier.fillMaxWidth().padding(top = HvSpace.s4), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(pos), style = HvType.caption.copy(color = textDim))
            Text(fmt(state.durationMs), style = HvType.caption.copy(color = textDim))
        }
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
