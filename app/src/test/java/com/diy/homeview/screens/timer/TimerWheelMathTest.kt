package com.diy.homeview.screens.timer

import org.junit.Assert.assertEquals
import org.junit.Test

class TimerWheelMathTest {
    @Test fun wrapKeepsNumbersInRange() {
        assertEquals(59, wrapIndex(-1))
        assertEquals(0, wrapIndex(60))
        assertEquals(5, wrapIndex(125))
    }

    @Test fun shortestDeltaTakesTheShortWay() {
        assertEquals(-1, shortestDelta(0, 59))
        assertEquals(1, shortestDelta(59, 0))
        assertEquals(-1, shortestDelta(4, 3))
        assertEquals(0, shortestDelta(7, 7))
        assertEquals(30, shortestDelta(0, 30))
    }

    @Test fun geometryPicksTheRightRing() {
        val g = WheelGeometry(1280f, 800f)
        assertEquals(Ring.Minutes, g.ringAt(g.cx - 420f, g.cy))
        assertEquals(Ring.Seconds, g.ringAt(g.cx - 250f, g.cy))
        assertEquals(null, g.ringAt(g.cx - 100f, g.cy))
        assertEquals(null, g.ringAt(g.cx - 560f, g.cy))
    }
}
