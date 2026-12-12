package com.diy.homeview.ui.display

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.diy.homeview.dev.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalTime

/** Normal = as always. Night = red look in a dark room. Standby = black screen with a small dim moving clock. */
enum class DisplayMode { Normal, Night, Standby }

/**
 * [mode] is what to show. [night] says the red look is on (it also applies in Standby at night, so the dim clock turns
 * red too). [dark] is the room.
 */
@Immutable
class DisplayState(val mode: DisplayMode, val night: Boolean, val dark: Boolean)

val LocalDisplayState = compositionLocalOf { DisplayState(DisplayMode.Normal, night = false, dark = false) }

/**
 * When the screen was last touched and whether the face is the screen shown. AppRoot writes it; the display state
 * reads it. (AppRoot's own idle timer only runs away from the face, so Standby needs this.)
 */
class TouchClock {
    var lastTouch by mutableLongStateOf(SystemClock.elapsedRealtime())
        private set
    var onFace by mutableStateOf(true)

    fun touch() {
        lastTouch = SystemClock.elapsedRealtime()
    }
}

/** Developer-panel overrides to test without waiting or darkening the room. Not saved: a restart is automatic again. */
object DisplayDebug {
    var forceNight by mutableStateOf(false)
    var forceStandby by mutableStateOf(false)
}

/** In a dark room Standby comes sooner. */
private const val DARK_STANDBY_MILLIS = 2 * 60_000L

/** Lux below this for [DARK_HOLD_MILLIS] = dark; above [LIGHT_ABOVE_LUX] for as long = light again. */
private const val DARK_BELOW_LUX = 5f
private const val LIGHT_ABOVE_LUX = 15f
private const val DARK_HOLD_MILLIS = 20_000L

/**
 * The one place that decides the display mode.
 * - Dark: the light sensor with a gap between the two thresholds and a 20 s hold, so a passing shadow or a lamp
 *   switching does not flip it. A device without a light sensor uses 10 PM to 6 AM.
 * - Standby: [TouchClock] says no touch for the set time while on the face (2 minutes when dark).
 */
@Composable
fun rememberDisplayState(touch: TouchClock, settings: AppSettings): DisplayState {
    val dark = rememberRoomDark(needed = settings.nightModeAuto || settings.standbyEnabled)

    var standby by remember { mutableStateOf(false) }
    val enabled = settings.standbyEnabled
    val minutes = settings.standbyMinutes
    LaunchedEffect(touch.lastTouch, touch.onFace, dark, enabled, minutes) {
        standby = false
        if (!enabled || !touch.onFace) return@LaunchedEffect
        val limit = if (dark) DARK_STANDBY_MILLIS else minutes * 60_000L
        val remaining = limit - (SystemClock.elapsedRealtime() - touch.lastTouch)
        if (remaining > 0) delay(remaining)
        standby = true
    }

    val night = DisplayDebug.forceNight || (settings.nightModeAuto && dark)
    val mode = when {
        DisplayDebug.forceStandby || standby -> DisplayMode.Standby
        night -> DisplayMode.Night
        else -> DisplayMode.Normal
    }
    return remember(mode, night, dark) { DisplayState(mode, night, dark) }
}

@Composable
private fun rememberRoomDark(needed: Boolean): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val sensor = remember { manager?.getDefaultSensor(Sensor.TYPE_LIGHT) }
    var lux by remember { mutableFloatStateOf(-1f) }
    var dark by remember { mutableStateOf(false) }

    if (sensor != null && manager != null) {
        // Listens only while the app is on screen (it used to keep the sensor on in the background), and only when
        // something uses it (the night look or the dim clock; see rememberDisplayState).
        val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        DisposableEffect(manager, sensor, owner, needed) {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    lux = event.values[0]
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            var on = false
            fun register() {
                if (!on && needed) on = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
            fun unregister() {
                if (on) manager.unregisterListener(listener)
                on = false
            }
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_START -> register()
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> unregister()
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            if (owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) register()
            onDispose {
                owner.lifecycle.removeObserver(observer)
                unregister()
            }
        }
        LaunchedEffect(Unit) {
            // 1 = dark side, 2 = light side, 0 = in between (no change). Leaving a side cancels a pending change.
            snapshotFlow { if (lux < 0f) 0 else if (lux < DARK_BELOW_LUX) 1 else if (lux > LIGHT_ABOVE_LUX) 2 else 0 }
                .collectLatest { side ->
                    if (side == 0) return@collectLatest
                    delay(DARK_HOLD_MILLIS)
                    dark = side == 1
                }
        }
    } else {
        // No light sensor: the clock decides.
        LaunchedEffect(Unit) {
            while (true) {
                val h = LocalTime.now().hour
                dark = h >= 22 || h < 6
                delay(60_000L)
            }
        }
    }
    return dark
}
