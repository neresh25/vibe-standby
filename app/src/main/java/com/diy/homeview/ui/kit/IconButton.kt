package com.diy.homeview.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected as selectedState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.Accent

/**
 * How an [IconButton] looks.
 *  - Glass: a round glass button (on scenes with something behind it).
 *  - Bare: just the glyph (transport controls).
 *  - Tonal: a solid surface-coloured circle (black scenes, where there is nothing to refract).
 *  - Filled: an accent-coloured circle with the ink that reads on it (start, end).
 */
enum class IconStyle { Glass, Bare, Tonal, Filled }

/** The four sizes of a round button. Glyphs are drawn at half the size (a bare glyph at full size). */
object IconButtonSize {
    val Small = 48.dp
    val Medium = 64.dp
    val Large = 72.dp
    val XLarge = 96.dp
}

/**
 * The one round icon button. [selected] shows a toggle that is on (a white disc with dark ink); it is announced as
 * selected. Every button has a [description] for screen readers.
 */
@Composable
fun IconButton(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = IconButtonSize.Medium,
    style: IconStyle = IconStyle.Glass,
    accent: Accent = Accent.Orange,
    selected: Boolean = false,
    enabled: Boolean = true,
    haptic: Haptic = Haptic.Tick,
) {
    val roles = LocalRoles.current
    if (!selected && enabled && (style == IconStyle.Glass || style == IconStyle.Bare)) {
        GlyphButton(glyph, description, onClick, modifier, size, tint = roles.inkPrimary, glass = style == IconStyle.Glass)
        return
    }
    val (fill, ink) = when {
        !enabled -> roles.fillSubtle to roles.inkDisabled
        selected -> roles.selected to roles.onSelected
        style == IconStyle.Filled -> roles.accentFill(accent) to roles.onAccent(accent)
        style == IconStyle.Tonal -> roles.surfaceHigh to roles.inkPrimary
        style == IconStyle.Bare -> androidx.compose.ui.graphics.Color.Transparent to roles.inkPrimary
        else -> roles.fillStrong to roles.inkPrimary
    }
    Box(
        modifier
            .size(size)
            .pressScale(if (enabled) onClick else null, description = description, haptic = haptic)
            .semantics { selectedState = selected; if (!enabled) disabled() }
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, size = size * 0.5f, tint = ink)
    }
}
