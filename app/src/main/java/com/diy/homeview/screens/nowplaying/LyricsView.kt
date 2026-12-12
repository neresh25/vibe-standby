package com.diy.homeview.screens.nowplaying

import androidx.compose.ui.graphics.TransformOrigin
import com.diy.homeview.ui.kit.IconButtonSize
import com.diy.homeview.ui.kit.IconButton
import com.diy.homeview.ui.theme.HvRadius
import androidx.compose.foundation.gestures.animateScrollBy
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.diy.homeview.data.lyrics.LyricLine
import com.diy.homeview.data.media.NowPlayingState
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphButton
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.theme.HvType

private val LyricStyle = HvType.lyric

/**
 * Lyrics view (landscape). Left column 400 dp: artwork 240 dp, title, artist, controls.
 * Right: the lyrics, current line at about 40% of the height. The current line fills word by word
 * (estimated, because LRCLIB only gives a start time per line). Tap a line to jump to it.
 */
@Composable
fun LyricsView(
    state: NowPlayingState,
    lyrics: LyricsUi,
    position: () -> Long,
    actions: NpActions,
    modifier: Modifier = Modifier,
) {
    val canvas = LocalCanvas.current
    val wide = canvas.isWide
    val roles = LocalRoles.current
    if (canvas.isPortrait) {
        UprightLyrics(state, lyrics, position, actions, modifier)
        return
    }
    // The info column and the lyrics sit together as one centred group: 400 + 56 + 728 = 1184 on the tablet (so the
    // column keeps its place at the 48 dp margin), with a wider 900 dp lyrics box on a wide phone.
    Row(
        modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(ColumnGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.width(InfoWidth),
            verticalArrangement = Arrangement.spacedBy(InfoGap),
        ) {
            ArtworkImage(state, Modifier.size(InfoArtSize), cornerRadius = HvRadius.inner)
            Column {
                Text(state.title, style = HvType.title2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(state.artist, style = HvType.body.copy(color = roles.inkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Highlighted lyrics button: tap to go back to the main view.
                IconButton(Glyph.Quote, stringResource(R.string.np_hide_lyrics), actions.onShowMain, size = IconButtonSize.Medium, selected = true)
                Row(horizontalArrangement = Arrangement.spacedBy(SmallTransportGap), verticalAlignment = Alignment.CenterVertically) {
                    GlyphButton(Glyph.Previous, stringResource(R.string.np_previous), actions.onPrevious, size = SmallSkipSize)
                    GlyphButton(
                        if (state.isPlaying) Glyph.Pause else Glyph.Play,
                        stringResource(if (state.isPlaying) R.string.np_pause else R.string.np_play),
                        actions.onTogglePlay,
                        size = SmallPlaySize,
                    )
                    GlyphButton(Glyph.Next, stringResource(R.string.np_next), actions.onNext, size = SmallSkipSize)
                }
                // Balances the lyrics button on the left, so the transport stays centred.
                Box(Modifier.size(BalanceSize))
            }
        }

        Box(
            Modifier.width(if (wide) WideLyricsWidth else LyricsWidth).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            val notice = HvType.title2.copy(fontWeight = FontWeight(400), color = roles.inkSecondary)
            when (lyrics) {
                is LyricsUi.Ready -> LyricsList(lyrics.lyrics.lines, position, actions.onSeek)
                LyricsUi.Loading -> Text(stringResource(R.string.np_loading_lyrics), style = notice)
                LyricsUi.Unavailable -> Text(stringResource(R.string.np_lyrics_unavailable), style = notice)
            }
        }
    }
}

/**
 * Upright lyrics: a small row at the top (artwork, title and artist, the lyrics button), the lyrics filling the middle,
 * and the transport at the bottom.
 */
@Composable
private fun UprightLyrics(state: NowPlayingState, lyrics: LyricsUi, position: () -> Long, actions: NpActions, modifier: Modifier) {
    val canvas = LocalCanvas.current
    val roles = LocalRoles.current
    val side = canvas.side(com.diy.homeview.ui.theme.HvDimens.contentMargin)
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = side)
            .padding(
                top = canvas.top(com.diy.homeview.ui.theme.HvDimens.contentMargin),
                bottom = com.diy.homeview.ui.theme.HvLayout.backBand + com.diy.homeview.ui.theme.HvSpace.s24,
            ),
        verticalArrangement = Arrangement.spacedBy(InfoGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InfoGap)) {
            ArtworkImage(state, Modifier.size(UprightArtSize), cornerRadius = HvRadius.inner)
            Column(Modifier.weight(1f)) {
                Text(state.title, style = HvType.title2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(state.artist, style = HvType.body.copy(color = roles.inkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(Glyph.Quote, stringResource(R.string.np_hide_lyrics), actions.onShowMain, size = IconButtonSize.Medium, selected = true)
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val notice = HvType.title2.copy(fontWeight = FontWeight(400), color = roles.inkSecondary)
            when (lyrics) {
                is LyricsUi.Ready -> LyricsList(lyrics.lyrics.lines, position, actions.onSeek)
                LyricsUi.Loading -> Text(stringResource(R.string.np_loading_lyrics), style = notice)
                LyricsUi.Unavailable -> Text(stringResource(R.string.np_lyrics_unavailable), style = notice)
            }
        }
        Row(
            Modifier.align(Alignment.CenterHorizontally),
            horizontalArrangement = Arrangement.spacedBy(SmallTransportGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphButton(Glyph.Previous, stringResource(R.string.np_previous), actions.onPrevious, size = SmallSkipSize)
            GlyphButton(
                if (state.isPlaying) Glyph.Pause else Glyph.Play,
                stringResource(if (state.isPlaying) R.string.np_pause else R.string.np_play),
                actions.onTogglePlay,
                size = SmallPlaySize,
            )
            GlyphButton(Glyph.Next, stringResource(R.string.np_next), actions.onNext, size = SmallSkipSize)
        }
    }
}

private val UprightArtSize = 120.dp

// The info column (400) + gap (56) + lyrics (728) = 1184 on the tablet; see LyricsView.
private val InfoWidth = 400.dp
private val ColumnGap = 56.dp
private val LyricsWidth = 728.dp
private val WideLyricsWidth = 900.dp
private val InfoArtSize = 240.dp

/** Between the artwork, the title block and the controls (between the 16 and 24 steps). */
private val InfoGap = 20.dp

// The small transport under the artwork.
private val SmallTransportGap = 14.dp
private val SmallSkipSize = 52.dp
private val SmallPlaySize = 72.dp
private val BalanceSize = 64.dp

/** Air above and below each lyric line (between the 12 and 16 steps). */
private val LinePadding = 14.dp

/** The blur on the two lines just sung. */
private val PastLineBlur = 4.dp

@Composable
private fun LyricsList(lines: List<LyricLine>, position: () -> Long, onSeek: (Long) -> Unit) {
    val currentIndex by remember(lines) { derivedStateOf { currentLineIndex(lines, position()) } }
    val listState = rememberLazyListState()
    val lite = !LocalAppSettings.current.blurEnabled
    var heightPx by remember { mutableIntStateOf(0) }
    val heightDp = with(LocalDensity.current) { heightPx.toDp() }

    // Keep the current line at about 40% of the height: glide whenever the line changes.
    LaunchedEffect(currentIndex, heightPx) {
        if (heightPx > 0) {
            val target = currentIndex.coerceAtLeast(0)
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == target }
            if (item != null) {
                // The next line is already laid out: glide by exactly the distance to the resting place. Item offsets
                // already count from the end of the top padding (the 40% line), so the offset is that distance.
                // (Subtracting the padding again left each line 40% short, so the current line sank to the bottom.)
                listState.animateScrollBy(item.offset.toFloat(), HvMotion.lyric(lite))
            } else {
                listState.animateScrollToItem(target)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { heightPx = it.height }
            .fadeEdges(),
        contentPadding = PaddingValues(top = heightDp * 0.4f, bottom = heightDp * 0.6f),
    ) {
        itemsIndexed(lines) { index, line ->
            val endMs = lines.getOrNull(index + 1)?.startMs ?: (line.startMs + 5_000)
            LyricLineItem(line, index, currentIndex, endMs, position, onSeek)
        }
    }
}

@Composable
private fun LyricLineItem(
    line: LyricLine,
    index: Int,
    currentIndex: Int,
    endMs: Long,
    position: () -> Long,
    onSeek: (Long) -> Unit,
) {
    val distance = index - currentIndex
    val blurEnabled = LocalAppSettings.current.blurEnabled
    val lite = !blurEnabled
    val alpha by animateFloatAsState(
        when {
            distance == 0 -> 1f
            distance in 1..2 -> 0.45f
            distance > 2 -> 0.30f
            else -> 0.22f // past lines fade
        },
        animationSpec = HvMotion.effect<Float>(lite),
        label = "lyricAlpha",
    )
    val scale by animateFloatAsState(
        if (distance == 0) 1f else 0.95f,
        animationSpec = HvMotion.nav<Float>(lite),
        label = "lyricScale",
    )
    // A fixed blur level by distance (never animated: an animated blur re-blurs every frame). The lines that
    // blur are already faded to about a fifth, so the step is not visible.
    val blur = if (distance in -2..-1 && blurEnabled) PastLineBlur else 0.dp

    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .blur(blur, BlurredEdgeTreatment.Unbounded)
            .pressScale(onClick = { onSeek(line.startMs) }, pressedScale = HvMotion.pressedScaleWide)
            .padding(vertical = LinePadding),
    ) {
        if (distance == 0) {
            WordFillText(line, endMs, position)
        } else {
            Text(line.text, style = LyricStyle)
        }
    }
}

/**
 * The current line. Each word brightens in turn. Words get time in proportion to their length, spread over the
 * line's duration (the time until the next line, at most 8 seconds).
 */
@Composable
private fun WordFillText(line: LyricLine, endMs: Long, position: () -> Long) {
    val words = remember(line) { line.text.split(' ').filter { it.isNotEmpty() } }
    val weights = remember(line) { words.map { it.length.coerceAtLeast(1) } }
    val totalWeight = remember(line) { weights.sum().coerceAtLeast(1) }
    val durationMs = (endMs - line.startMs).coerceIn(1_000L, 8_000L)
    val ink = LocalRoles.current.inkPrimary
    // Changes every 40 ms, so the text updates about 25 times a second, not every frame.
    val step by remember(line) { derivedStateOf { ((position() - line.startMs) / 40L).coerceAtLeast(0L) } }

    val text = remember(line, step, ink) {
        val progress = (step * 40f) / durationMs
        buildAnnotatedString {
            var before = 0
            words.forEachIndexed { i, word ->
                val from = before.toFloat() / totalWeight
                val to = (before + weights[i]).toFloat() / totalWeight
                val p = ((progress - from) / (to - from)).coerceIn(0f, 1f)
                withStyle(SpanStyle(color = ink.copy(alpha = 0.40f + 0.60f * p))) { append(word) }
                if (i < words.lastIndex) append(" ")
                before += weights[i]
            }
        }
    }
    Text(text, style = LyricStyle)
}

private fun currentLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
    var result = -1
    for (i in lines.indices) {
        if (lines[i].startMs <= positionMs) result = i else break
    }
    return result
}

/** Fades the top and bottom edges of a scrolling list to transparent. */
private fun Modifier.fadeEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.12f to Color.Black,
                0.85f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
