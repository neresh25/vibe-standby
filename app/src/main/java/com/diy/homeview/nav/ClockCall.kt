package com.diy.homeview.nav

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Charging started: go to the clock face, wherever the app was left (Neresh, 2026-12-07: plugging in should only
 * ever open the clock face, never the last app screen). HomeViewRoot asks; AppRoot closes any open app and FacesHost
 * closes the face picker and turns to the Clock face. Each of them only acts on asks made after it was built.
 */
@Stable
class ClockCall {
    /** How many times it has been asked. */
    var count by mutableIntStateOf(0)
        private set

    /**
     * true: the app is on screen, so move with the usual motion. false: jump at once (the app was away and the
     * charging hello starts on black, which hides the jump).
     */
    var animate = false
        private set

    fun ask(animate: Boolean) {
        this.animate = animate
        count++
    }
}
