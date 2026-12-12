package com.diy.homeview.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/** The live clock updates at most this often: about 30 times a second. */
private const val LiveClockStepMillis = 32L

/**
 * Clock time as a lambda, so only drawing (not composition) re-runs.
 * With [live] = true it updates about 30 times a second (a smooth sweeping seconds hand). The panel runs at 120 Hz,
 * and the hand looks the same at 30 but costs a quarter of the drawing (measured: 73 % of a CPU core at 120 fps on the S23).
 * With [live] = false it returns the time once, for thumbnails.
 */
@Composable
fun rememberNowMillis(live: Boolean = true): () -> Long {
    val state = remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (live) {
        // Sleeps between steps instead of waking on every display frame (120 a second on the S23) to check whether a
        // step is due: the same 30 updates a second, without the 90 empty wake-ups (Phase 5).
        LaunchedEffect(Unit) {
            while (true) {
                state.longValue = System.currentTimeMillis()
                delay(LiveClockStepMillis)
            }
        }
    }
    return { state.longValue }
}

/**
 * Clock time that changes once a minute, just after the minute starts. For a face shown blurred behind something
 * (the home screen): nothing needs to be redrawn between minutes, so the blurred picture stays cached.
 */
@Composable
fun rememberMinuteMillis(): () -> Long {
    val state = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            state.longValue = now
            delay(60_000L - now % 60_000L + 50L)
        }
    }
    return { state.longValue }
}

/** Today's date, refreshed every 30 seconds so it rolls over at midnight. */
@Composable
fun rememberToday(): State<LocalDate> = produceState(LocalDate.now()) {
    while (true) {
        delay(30_000)
        value = LocalDate.now()
    }
}

/**
 * The time as text like "10:09" (no AM/PM), in the phone's 12- or 24-hour setting. Updates when the minute changes, and
 * the 12/24 choice is read again each minute, so changing it in Android settings shows up within a minute.
 */
@Composable
fun rememberTimeText(): State<String> {
    val context = androidx.compose.ui.platform.LocalContext.current
    return produceState(formatClock(System.currentTimeMillis(), android.text.format.DateFormat.is24HourFormat(context))) {
        while (true) {
            val now = System.currentTimeMillis()
            value = formatClock(now, android.text.format.DateFormat.is24HourFormat(context))
            delay(60_000L - now % 60_000L + 50L) // wake just after the next minute starts
        }
    }
}

internal fun formatClock(epochMillis: Long, twentyFourHour: Boolean): String {
    val t = java.time.Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
    val hour = if (twentyFourHour) t.hour else if (t.hour % 12 == 0) 12 else t.hour % 12
    return if (twentyFourHour) "%02d:%02d".format(hour, t.minute) else "%d:%02d".format(hour, t.minute)
}

/** Epoch millis of today at the given local time. Used for previews and thumbnails (10:09:36). */
fun fixedClockMillis(hour: Int, minute: Int, second: Int): Long =
    LocalDate.now().atTime(hour, minute, second).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Milliseconds since local midnight for an epoch time. */
internal fun localDayMillis(epochMillis: Long): Long {
    val offset = TimeZone.getDefault().getOffset(epochMillis)
    return Math.floorMod(epochMillis + offset, 86_400_000L)
}
