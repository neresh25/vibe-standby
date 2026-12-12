package com.diy.homeview.screens.standby

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.kit.rememberMinuteMillis
import com.diy.homeview.ui.kit.rememberToday
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.HvType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

// Standby is always dark: the time is the secondary ink (70% white), the date the tertiary (50% white). The night
// filter on the root turns both red in a dark room.
private val TimeInk = HvRoles.Dark.inkSecondary
private val DateInk = HvRoles.Dark.inkTertiary

/** How far the clock may wander from the centre, in dp, each way. Small enough that it never has to be searched for. */
private const val DriftDp = 18f

/**
 * Standby, the night view: an opaque black screen with one huge, calm clock in the middle and the date in small
 * type under it (no events, no song: at 3 AM only the time matters). Readable from across the room half asleep.
 *
 * Burn-in: the clock never jumps. Once a minute it glides a few dp to a new spot around the centre, so no pixel holds
 * the same thing for long. Nothing is redrawn between minutes. Any touch wakes it ([onWake]); the touch is used up
 * here and does not reach the face behind. At night the root's red filter turns the greys red.
 */
@Composable
fun StandbyScreen(visible: Boolean, onWake: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(HvMotion.time(HvMotion.standbyFadeInMillis)), exit = fadeOut(HvMotion.time(HvMotion.standbyFadeOutMillis))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(HvColors.background)
                .pointerInput(Unit) { detectTapGestures(onPress = { onWake() }) },
        ) {
            StandbyContent(Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun StandbyContent(modifier: Modifier) {
    val minute = rememberMinuteMillis()
    val epochMinute = minute() / 60_000L
    // A new spot each minute, spread by the golden ratio so it does not repeat soon. (Double: the minute count is about
    // 29 million, too big for a Float to keep its fraction.) The result is -1..1 around the centre.
    val fx by animateFloatAsState(frac(epochMinute * 0.618034) * 2f - 1f, HvMotion.time(HvMotion.standbyGlideMillis), label = "fx")
    val fy by animateFloatAsState(frac(epochMinute * 0.381966 + 0.3) * 2f - 1f, HvMotion.time(HvMotion.standbyGlideMillis), label = "fy")

    // "H:mm" or "h:mm" by the phone's 12/24-hour setting (no AM/PM on the big clock); changes with the minute above.
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val time = remember(epochMinute, is24) { formatTime(minute(), is24) }
    val today by rememberToday()

    Column(
        modifier.offset(x = (fx * DriftDp).dp, y = (fy * DriftDp).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(time, style = HvType.clockStyle(HvType.numeralL).copy(color = TimeInk, fontWeight = FontWeight.Light), maxLines = 1)
        Text(
            today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
            style = HvType.headline.copy(color = DateInk, fontWeight = FontWeight.Normal),
        )
    }
}

private fun formatTime(epochMillis: Long, is24: Boolean): String {
    val t = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
    val hour = if (is24) t.hour else if (t.hour % 12 == 0) 12 else t.hour % 12
    return "%d:%02d".format(hour, t.minute)
}

private fun frac(v: Double): Float = (v - floor(v)).toFloat()
