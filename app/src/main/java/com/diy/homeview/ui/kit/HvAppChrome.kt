package com.diy.homeview.ui.kit

import androidx.compose.foundation.background
import com.diy.homeview.ui.theme.HvRadius
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The thin pill near the bottom of every screen except the face. It is the hint for swiping up to go home, and
 * tapping it does the same. Dark fill with a light edge so it can be seen on light screens (Calendar) and dark
 * ones. The touch area is bigger than the pill. It sits above Android's own gesture area at the very bottom.
 */
@Composable
fun HomeIndicator(onClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val shape = HvRadius.full
    Box(
        modifier
            .size(width = 134.dp, height = 32.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 134.dp, height = 5.dp)
                .background(Color.Black.copy(alpha = 0.38f), shape)
                .border(1.dp, Color.White.copy(alpha = 0.35f), shape),
        )
    }
}
