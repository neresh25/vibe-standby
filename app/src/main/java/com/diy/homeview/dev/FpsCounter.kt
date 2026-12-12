package com.diy.homeview.dev

import android.app.Activity
import com.diy.homeview.ui.theme.HvRadius
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

private class FrameCounters {
    val frames = AtomicInteger(0)
    val worstNanos = AtomicLong(0)
}

/**
 * Frames that were really drawn in the last second, and the slowest one ("12 fps · worst 9 ms").
 * It listens to the window's frame metrics (reported only when a frame is drawn) and never asks for frames itself,
 * so an idle screen reads 0 and a screen that does needless redraws shows it. The frames its own text update
 * causes are subtracted (about two per change), so it reads 1–2 fps low while a screen is busy.
 */
@Composable
fun FpsCounter(modifier: Modifier = Modifier) {
    val view = LocalView.current
    val counters = remember { FrameCounters() }
    var label by remember { mutableStateOf("0 fps") }

    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val thread = HandlerThread("fps-metrics").apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            counters.frames.incrementAndGet()
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            counters.worstNanos.accumulateAndGet(total) { a, b -> maxOf(a, b) }
        }
        window?.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        onDispose {
            window?.removeOnFrameMetricsAvailableListener(listener)
            thread.quitSafely()
        }
    }

    LaunchedEffect(Unit) {
        // Changing the label draws about two frames in the next second. Those are the counter's own and are taken
        // off, so an idle screen reads 0 and, once the text stops changing, nothing is drawn at all.
        var ownFrames = 0
        while (true) {
            delay(1000)
            val frames = counters.frames.getAndSet(0)
            val worstMs = counters.worstNanos.getAndSet(0) / 1_000_000L
            val real = (frames - ownFrames).coerceAtLeast(0)
            val next = "$real fps · worst ${if (real == 0) 0 else worstMs} ms"
            ownFrames = if (next != label) 2 else 0
            label = next
        }
    }

    Text(
        text = label,
        style = HvType.caption.copy(color = Color.White),
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(HvRadius.small))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
