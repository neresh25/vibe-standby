package com.diy.homeview

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.diy.homeview.ui.display.currentChargeState

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Full-screen. HomeViewRoot keeps the screen on only while charging, so an unplugged phone can sleep.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Until the first charging reading arrives, behave as before.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val settings = com.diy.homeview.dev.AppSettings.from(applicationContext)
        // Opened by the personal build's smart start while the phone is locked: show at once over the lock screen and
        // turn the screen on (the standby display), instead of waiting for the first charging reading.
        // The activity is exported (it is the launcher entry), so any app could set this extra: it only counts when
        // the phone really is on a charger, which is the only time the smart start sends it.
        if (intent?.getBooleanExtra(EXTRA_FROM_CHARGER, false) == true && settings.showOverLock &&
            currentChargeState(this).charging &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1
        ) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        com.diy.homeview.edition.Edition.onAppStart(applicationContext, settings)

        val host = ActivityHost(this) { settings.showOverLock }
        setContent { HomeViewRoot(host) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() // bars come back after a system dialog or settings page
    }

    companion object {
        /** Set on the intent when the smart start (personal build) opens Vibe because charging began. */
        const val EXTRA_FROM_CHARGER = "com.diy.homeview.FROM_CHARGER"
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
