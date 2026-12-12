package com.diy.homeview.screens.home

import androidx.compose.animation.animateColorAsState
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.theme.HvSpace
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import com.diy.homeview.R
import com.diy.homeview.data.buds.LocalBudsControl
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.data.buds.LocalBudsState
import com.diy.homeview.data.buds.NoiseMode
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.disabled
import com.diy.homeview.ui.kit.Haptic

private val ButtonSize = 56.dp
private val ItemWidth = 190.dp

/** Top and bottom padding: a little under s24, so the heading, four buttons and their labels fit the one-row tile. */
private val TileVerticalPadding = 20.dp

/** The track between buttons: its thickness and the air it leaves next to each circle. */
private val TrackHeight = 3.dp
private val TrackInset = 6.dp

/**
 * Noise control for the Galaxy Buds, under the buds tile. The heading, then four modes spread across the tile and
 * joined by a thin track (the layout of Galaxy Wearable's control; the icons are our own): Off, Ambient sound,
 * Adaptive, Noise cancelling. The lit circle is the buds' current mode (it follows changes made on the buds or in
 * Galaxy Wearable); tapping another switches the buds. Greyed out with "Not connected" while not connected.
 * Cheap: nothing redraws unless the mode or the connection changes.
 */
@Composable
fun NoiseTile(text: Color, textDim: Color, modifier: Modifier = Modifier) {
    val buds by LocalBudsState.current.collectAsState()
    val control = LocalBudsControl.current
    val connected = buds?.connected == true
    val mode = buds?.noise.takeIf { connected }
    val track = text.copy(alpha = 0.22f)

    // Taps between the buttons must not reach the face (a tap on the face opens the home screen).
    GlassTile(modifier.pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().padding(horizontal = HvSpace.s24, vertical = TileVerticalPadding)) {
            TileHeader(Glyph.Speaker, stringResource(R.string.home_noise_control))
            // Same place and style as the Buds tile's status line: under the heading.
            if (!connected) {
                Text(stringResource(R.string.home_not_connected), style = HvType.body.copy(color = textDim), maxLines = 1, modifier = Modifier.padding(top = HvSpace.s8))
            }
            Spacer(Modifier.weight(1f))
            // Each mode is ItemWidth wide, or a quarter of the tile when that is narrower (the upright Home face).
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val itemWidth = minOf(ItemWidth, maxWidth / 4)
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (connected) 1f else 0.4f)
                    .drawBehind {
                        // The track: short bars joining neighbouring circles, level with their centres.
                        val item = itemWidth.toPx()
                        val r = ButtonSize.toPx() / 2
                        val gap = (size.width - item * 4) / 3
                        val y = r
                        for (i in 0 until 3) {
                            val from = item / 2 + i * (item + gap) + r + TrackInset.toPx()
                            val to = item / 2 + (i + 1) * (item + gap) - r - TrackInset.toPx()
                            if (to > from) {
                                val h = TrackHeight.toPx()
                                drawRoundRect(track, Offset(from, y - h / 2), Size(to - from, h), CornerRadius(h / 2))
                            }
                        }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                for (m in NoiseMode.entries) {
                    NoiseButton(
                        mode = m,
                        selected = m == mode,
                        text = text,
                        textDim = textDim,
                        onClick = if (connected) ({ if (m != mode) control.setNoise(m) }) else null,
                        width = itemWidth,
                    )
                }
            }
            }
        }
    }
}

@StringRes
private fun NoiseMode.label(): Int = when (this) {
    NoiseMode.Off -> R.string.home_noise_off
    NoiseMode.Ambient -> R.string.home_noise_ambient
    NoiseMode.Adaptive -> R.string.home_noise_adaptive
    NoiseMode.NoiseCancelling -> R.string.home_noise_cancelling
}

@Composable
private fun NoiseButton(mode: NoiseMode, selected: Boolean, text: Color, textDim: Color, onClick: (() -> Unit)?, width: androidx.compose.ui.unit.Dp = ItemWidth) {
    val lite = !LocalAppSettings.current.blurEnabled
    val roles = LocalRoles.current
    val label = stringResource(mode.label())
    val fill by animateColorAsState(if (selected) roles.selected else text.copy(alpha = 0.14f), HvMotion.toggle(lite), label = "noiseFill")
    val ink by animateColorAsState(if (selected) roles.onSelected else text, HvMotion.toggle(lite), label = "noiseInk")
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(ButtonSize)
                .pressScale(onClick, description = label, role = Role.RadioButton, haptic = Haptic.Tick)
                .semantics { this.selected = selected; if (onClick == null) disabled() }
                .background(fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            NoiseGlyph(mode, ink, Modifier.size(ButtonSize * 0.5f))
        }
        Spacer(Modifier.height(HvSpace.s8))
        Text(
            label,
            style = HvType.caption.copy(color = if (selected) text else textDim, textAlign = TextAlign.Center),
            // Two lines when the mode is narrow ("Noise / cancelling"); one when there is room.
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Our own simple glyphs, drawn on a 24-unit grid. */
@Composable
private fun NoiseGlyph(mode: NoiseMode, c: Color, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension / 24f
        withTransform({ scale(s, s, pivot = Offset.Zero) }) {
            val w = 2.2f
            when (mode) {
                // A ring with a slash: nothing on.
                NoiseMode.Off -> {
                    drawCircle(c, 8.5f, Offset(12f, 12f), style = Stroke(w))
                    drawLine(c, Offset(6f, 18f), Offset(18f, 6f), w, StrokeCap.Round)
                }
                // Sound coming in from both sides to a dot.
                NoiseMode.Ambient -> {
                    drawCircle(c, 2.4f, Offset(12f, 12f))
                    waves(c, w, left = true)
                    waves(c, w, left = false)
                }
                // Half let in, half shut out: a ring, half filled, with one wave on the open side.
                NoiseMode.Adaptive -> {
                    drawCircle(c, 6.5f, Offset(12f, 12f), style = Stroke(w))
                    drawArc(c, 90f, 180f, true, Offset(5.5f, 5.5f), Size(13f, 13f))
                    drawArc(c, -45f, 90f, false, Offset(2.5f, 2.5f), Size(19f, 19f), style = Stroke(w, cap = StrokeCap.Round))
                }
                // A solid dot inside a closed ring: outside sound shut out.
                NoiseMode.NoiseCancelling -> {
                    drawCircle(c, 9f, Offset(12f, 12f), style = Stroke(w))
                    drawCircle(c, 5f, Offset(12f, 12f))
                }
            }
        }
    }
}

private fun DrawScope.waves(c: Color, w: Float, left: Boolean) {
    val start = if (left) 135f else -45f
    for (r in listOf(5.5f, 9.5f)) {
        drawArc(c, start, 90f, false, Offset(12f - r, 12f - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
    }
}
