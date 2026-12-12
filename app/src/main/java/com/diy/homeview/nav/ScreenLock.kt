package com.diy.homeview.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * "Stay on this screen": while [locked] and Now Playing is the shown screen, the 60 s idle return to the face is
 * skipped, so lyrics or the album art can stay up. Memory only; AppRoot clears it as soon as Now Playing is left.
 */
class ScreenLock {
    var locked by mutableStateOf(false)
}

val LocalScreenLock = staticCompositionLocalOf { ScreenLock() }
