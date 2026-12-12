package com.diy.homeview.ui.display

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * Private mode (DECISIONS D16): while Vibe shows over the lock screen, anyone near the phone can see it. Then the
 * calendar shows no event titles, Ride Home is hidden, and opening an app asks for the PIN or fingerprint first.
 */
@Stable
class Privacy(
    private val lockedState: State<Boolean>,
    private val unlock: (onUnlocked: () -> Unit) -> Unit,
) {
    /** True while the phone is locked: personal details stay hidden. */
    val locked: Boolean get() = lockedState.value

    /** Runs [action] at once when the phone is unlocked; otherwise asks for the unlock first, then runs it. */
    fun whenUnlocked(action: () -> Unit) {
        if (!locked) action() else unlock(action)
    }

    companion object {
        /** Previews and tests: never locked. */
        val Open = Privacy(mutableStateOf(false)) { it() }
    }
}

val LocalPrivacy = staticCompositionLocalOf { Privacy.Open }

/**
 * Follows the lock screen: read again when Vibe comes to the front, when the screen goes off (the phone locks) and
 * when the user unlocks. No polling.
 */
@Composable
fun rememberPrivacy(unlock: (onUnlocked: () -> Unit) -> Unit): Privacy {
    val context = LocalContext.current.applicationContext
    val keyguard = remember { context.getSystemService(KeyguardManager::class.java) }
    val locked = remember { mutableStateOf(keyguard?.isKeyguardLocked == true) }
    fun refresh() {
        locked.value = keyguard?.isKeyguardLocked == true
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) refresh()
        }
        owner.lifecycle.addObserver(observer)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                // The screen going off locks the phone (sometimes after a delay): treat it as locked straight away, so
                // nothing private is on screen when it comes back on.
                if (intent.action == Intent.ACTION_SCREEN_OFF) locked.value = true else refresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return remember { Privacy(locked) { done -> unlock { refresh(); done() } } }
}
