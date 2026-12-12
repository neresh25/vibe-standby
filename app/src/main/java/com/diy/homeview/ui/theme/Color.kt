package com.diy.homeview.ui.theme

import androidx.compose.ui.graphics.Color

/** Theme tokens. Screens must use these, never raw colours. */
object HvColors {
    val background = Color(0xFF000000)
    val surfaceDark = Color(0xFF111418)

    // Text
    val textPrimary = Color(0xFFFFFFFF)
    val textSecondary = Color(0xB3FFFFFF) // white at 70%

    // Glass tile (the full glass look; lite mode draws its own solid fill inside GlassTile)
    val glassFill = Color(0x26FFFFFF)      // white at 15%
    val glassEdge = Color(0x59FFFFFF)      // white at 35%

    // Accents
    val todayRed = Color(0xFFFF3B30)
    val timerOrange = Color(0xFFFF9F0A)
    val weekdayYellow = Color(0xFFFFD60A)
    /** Ride Home: marks the cheaper fare. */
    val cheaperGreen = Color(0xFF30D158)

    // Home Modular face tints
    val tintAmber = Color(0xFFFF8A1F)
    val tintTeal = Color(0xFF1FB5A0)
    val tintPurple = Color(0xFF7B5CFF)
    val tintSilver = Color(0xFFC9C9CC) // neutral grey, no blue cast
    val tintGraphite = Color(0xFF3A3A3C)
}
