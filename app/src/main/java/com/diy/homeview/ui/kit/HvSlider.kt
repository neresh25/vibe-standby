package com.diy.homeview.ui.kit

import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.dev.LocalAppSettings
import androidx.compose.animation.core.animateFloatAsState
import com.diy.homeview.ui.theme.HvColors
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvType

/**
 * Horizontal slider: white for the filled part, translucent for the rest. Tap or drag to set it.
 * [fraction] is read while drawing (0..1), so a moving value does not recompose anything.
 * [onPreview] fires while dragging. [onCommit] fires once when the finger lifts or on a tap.
 */
@Composable
fun HvSlider(
    fraction: () -> Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onPreview: (Float) -> Unit = {},
    trackHeight: Dp = 10.dp,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color(0x4DFFFFFF),
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val lite = !LocalAppSettings.current.blurEnabled
    val grow by animateFloatAsState(if (dragFraction != null) 1.6f else 1f, HvMotion.effect(lite), label = "sliderGrow")

    Box(
        modifier
            .height(44.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset -> onCommit((offset.x / widthPx).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = (offset.x / widthPx).coerceIn(0f, 1f)
                        dragFraction = f
                        onPreview(f)
                    },
                    onDragEnd = {
                        dragFraction?.let(onCommit)
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                    onHorizontalDrag = { change, _ ->
                        val f = (change.position.x / widthPx).coerceIn(0f, 1f)
                        dragFraction = f
                        onPreview(f)
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val h = trackHeight.toPx() * grow
            val top = (size.height - h) / 2f
            drawRoundRect(inactiveColor, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2f))
            val f = (dragFraction ?: fraction()).coerceIn(0f, 1f)
            drawRoundRect(activeColor, Offset(0f, top), Size(size.width * f, h), CornerRadius(h / 2f))
        }
    }
}

/**
 * Song progress bar with the elapsed time on the left and the remaining time ("-0:59") on the right.
 * [positionMs] is read while drawing. Seeking calls [onSeek] once, when the finger lifts.
 */
@Composable
fun Scrubber(
    positionMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var preview by remember { mutableStateOf<Float?>(null) }
    val duration = durationMs.coerceAtLeast(1L)
    // Only changes once per second, so the labels recompose once per second, not every frame.
    val shownSeconds by remember(duration) {
        derivedStateOf { (preview?.let { (it * duration).toLong() } ?: positionMs()) / 1000L }
    }

    Column(modifier) {
        HvSlider(
            fraction = { positionMs().toFloat() / duration },
            onPreview = { preview = it },
            onCommit = {
                preview = null
                onSeek((it * duration).toLong())
            },
            modifier = Modifier.fillMaxWidth(),
            trackHeight = 6.dp, // thin
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
            Text(formatTime(shownSeconds), style = HvType.clockStyle(HvType.caption).copy(color = HvColors.textSecondary))
            Text(
                "-" + formatTime((duration / 1000L - shownSeconds).coerceAtLeast(0L)),
                style = HvType.clockStyle(HvType.caption).copy(color = HvColors.textSecondary),
            )
        }
    }
}

private fun formatTime(totalSeconds: Long): String = "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
