package com.diy.homeview.ui.kit

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * The one place haptics are fired from, so every screen feels the same.
 * [tick] is the light tick for snaps, toggles and choosing one of several options.
 * [confirm] is the firmer one for a completed action: going back, a timer starting, a lock unlocking.
 * [longPress] marks a press that was held on purpose (the face picker, the developer corner).
 * [reject] says "not now" (Android 11 and up; nothing on older versions).
 */
@Immutable
class HvHaptics(private val view: View) {
    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK
        view.performHapticFeedback(constant)
    }

    fun longPress() {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun reject() {
        if (Build.VERSION.SDK_INT >= 30) view.performHapticFeedback(HapticFeedbackConstants.REJECT)
    }
}

@Composable
fun rememberHaptics(): HvHaptics {
    val view = LocalView.current
    return remember(view) { HvHaptics(view) }
}
