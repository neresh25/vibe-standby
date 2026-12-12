package com.diy.homeview.data.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/**
 * Spotify refuses to change the volume of a phone ("VOLUME_CONTROL_DISALLOW"), and the 100 it reports for one is not
 * real. When the music plays on this very phone, the volume is the phone's own music volume, so the app reads and
 * sets that through AudioManager instead (no permission needed). [percent] follows the hardware volume buttons too.
 */
class PhoneVolume internal constructor(private val audio: AudioManager, private val state: MutableIntState) {
    val percent: Int get() = state.intValue

    fun set(percent: Int) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val step = (percent.coerceIn(0, 100) / 100f * max).roundToInt()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
        // Not read back: the system can answer with the old value for a moment.
        state.intValue = (step * 100f / max.coerceAtLeast(1)).roundToInt()
    }
}

private fun read(audio: AudioManager): Int {
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    return (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
}

/** Non-null only while Spotify's playing device is this phone (its name is the phone's model, e.g. "SM-S918B"). */
@Composable
fun rememberPhoneVolume(deviceName: String?): PhoneVolume? {
    val context = LocalContext.current
    val isPhone = deviceName != null && deviceName.equals(Build.MODEL, ignoreCase = true)
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val percent = remember { mutableIntStateOf(read(audio)) }
    DisposableEffect(isPhone) {
        if (!isPhone) return@DisposableEffect onDispose { }
        percent.intValue = read(audio)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                percent.intValue = read(audio)
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    return remember(isPhone) { if (isPhone) PhoneVolume(audio, percent) else null }
}
