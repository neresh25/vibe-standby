package com.diy.homeview.dev

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.diy.homeview.ui.theme.HvDimens
import kotlinx.coroutines.withTimeoutOrNull
import com.diy.homeview.ui.kit.rememberHaptics

/**
 * Holding a finger for 3 seconds inside the top-left 80 x 80 dp corner calls [onOpen].
 * It only watches touches (it never consumes them), so buttons under the corner keep working.
 * Put it on the root container of the canvas.
 */
fun Modifier.devHotCorner(onOpen: () -> Unit): Modifier = composed {
    val currentOnOpen = rememberUpdatedState(onOpen)
    val haptics = rememberHaptics()
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val corner = HvDimens.hotCorner.toPx()
            if (down.position.x > corner || down.position.y > corner) return@awaitEachGesture

            // true if the finger lifted (or left the corner) in time, null if the 3 seconds ran out first.
            val timedOut = withTimeoutOrNull(HvDimens.hotCornerHoldMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: break
                    if (!change.pressed) break
                    if (change.position.x > corner * 1.5f || change.position.y > corner * 1.5f) break
                }
                true
            } == null
            if (timedOut) {
                haptics.longPress()
                currentOnOpen.value()
            }
        }
    }
}
