package com.diy.homeview.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable

@Composable
fun HomeViewTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = HvColors.background,
            surface = HvColors.surfaceDark,
            primary = HvColors.timerOrange,
        ),
    ) {
        // The default ink for text that names no colour; each scene replaces it with its own roles (ProvideScene).
        CompositionLocalProvider(LocalContentColor provides HvColors.textPrimary, content = content)
    }
}
