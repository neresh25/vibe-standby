package com.diy.homeview.ui.kit

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/** The height of a [TileHeader]. */
val TileHeaderHeight = 48.dp

/**
 * The top line of every multi-cell tile (the Info tiles, the home-screen widgets, the Buds and Noise tiles): a round
 * glass bubble with a glyph, then the title in small capitals, then an optional trailing piece. One header, so every
 * tile starts the same way whatever it shows below. Colours come from the scene's roles, so it reads on light and dark.
 */
@Composable
fun TileHeader(
    glyph: Glyph,
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** On top of artwork: a dark glass bubble and white ink, whatever the scene. */
    onArt: Boolean = false,
) {
    val roles = LocalRoles.current
    val ink = if (onArt) Color.White else roles.inkPrimary
    val inkDim = if (onArt) Color.White else roles.inkSecondary
    Row(modifier.height(TileHeaderHeight), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(TileHeaderHeight)
                .background(if (onArt) Color(0x59000000) else roles.fillStrong, CircleShape)
                .border(1.dp, if (onArt) Color(0x66FFFFFF) else roles.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(glyph, size = 26.dp, tint = ink)
        }
        Text(
            title.uppercase(),
            style = HvType.eyebrow.copy(color = inkDim),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = HvSpace.s16),
        )
        if (trailing != null) Box(Modifier.padding(start = HvSpace.s8)) { trailing() }
    }
}
