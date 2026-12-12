package com.diy.homeview.ui.display

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner

/** Whether the phone is on a charger, and the battery level in percent. */
@Immutable
data class ChargeState(val charging: Boolean, val level: Int)

private fun Intent?.toChargeState(): ChargeState {
    if (this == null) return ChargeState(charging = false, level = -1)
    val plugged = getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    return ChargeState(plugged, if (level < 0) -1 else (level * 100 / scale))
}

/**
 * The charging state. The receiver is registered only while the screen is shown (between the lifecycle's start and
 * stop), so nothing listens in the background. The battery broadcast is sticky, so the first value is right away.
 */
@Composable
fun rememberChargeState(): State<ChargeState> {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val state = remember {
        mutableStateOf(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)).toChargeState())
    }
    DisposableEffect(owner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val next = intent.toChargeState()
                if (next != state.value) state.value = next
            }
        }
        var registered = false
        fun register() {
            if (registered) return
            registered = true
            state.value = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)).toChargeState()
        }
        fun unregister() {
            if (!registered) return
            registered = false
            runCatching { context.unregisterReceiver(receiver) }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> register()
                Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) register()
        onDispose {
            owner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
    return state
}

/** The charging state right now (the battery broadcast is sticky, so this needs no receiver). */
fun currentChargeState(context: Context): ChargeState =
    context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)).toChargeState()
