package com.diy.homeview.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/** How a [PillButton] looks. Glass is a soft translucent fill, Tonal a solid surface (black scenes), Filled an accent colour. */
enum class PillStyle { Glass, Tonal, Filled }

/**
 * A text button with a pill shape, at least 48 dp tall. One component for "Done", "Customise", "Turn on Ride Reader" and
 * the like. Colours come from the scene's roles, so it reads on a dark and on a light scene.
 */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Glass,
    accent: Accent = Accent.Orange,
    glyph: Glyph? = null,
    enabled: Boolean = true,
    haptic: Haptic = Haptic.Tick,
) {
    val roles = LocalRoles.current
    val ink = when {
        !enabled -> roles.inkDisabled
        style == PillStyle.Filled -> roles.onAccent(accent)
        else -> roles.inkPrimary
    }
    val base = modifier
        .heightIn(min = 48.dp)
        .pressScale(if (enabled) onClick else null, haptic = haptic)
        .clip(HvRadius.full)
    val styled = when (style) {
        PillStyle.Glass -> base.background(roles.fillSubtle).border(1.dp, roles.fillStrong, HvRadius.full)
        PillStyle.Tonal -> base.background(roles.surfaceHigh)
        PillStyle.Filled -> base.background(if (enabled) roles.accentFill(accent) else roles.fillStrong)
    }
    Row(
        styled.then(if (enabled) Modifier else Modifier.semantics { disabled() }).padding(horizontal = HvSpace.s24, vertical = HvSpace.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            GlyphIcon(glyph, size = 26.dp, tint = ink)
            Spacer(Modifier.width(HvSpace.s8))
        }
        Text(label, style = HvType.label.copy(color = ink))
    }
}

/**
 * A small label with a tinted fill ("All day", "Cancelled", "Today"). Give [onClick] to make it a chip you can tap.
 * [ink] and [fill] are free for a colour that comes from data (an event's colour); use the [Accent] overload otherwise.
 */
@Composable
fun Tag(text: String, ink: Color, fill: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Box(
        modifier
            .then(if (onClick != null) Modifier.pressScale(onClick) else Modifier)
            .clip(HvRadius.full)
            .background(fill)
            .padding(horizontal = HvSpace.s12, vertical = HvSpace.s4),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = HvType.micro.copy(color = ink, fontWeight = FontWeight.SemiBold))
    }
}

/** A [Tag] in one of the four accents: dark enough ink on a light scene, 12% of the accent behind it. */
@Composable
fun Tag(text: String, accent: Accent, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val roles = LocalRoles.current
    Tag(text, roles.accentInk(accent), roles.accentFill(accent).copy(alpha = 0.12f), modifier, onClick)
}

/** An accent-filled emphasis ("LKR 54 less"): the accent colour with the ink that reads on it. */
@Composable
fun Badge(text: String, accent: Accent = Accent.Green, modifier: Modifier = Modifier) {
    val roles = LocalRoles.current
    Box(
        modifier
            .clip(HvRadius.full)
            .background(roles.accentFill(accent))
            .padding(horizontal = HvSpace.s12, vertical = HvSpace.s4),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = HvType.label.copy(color = roles.onAccent(accent), fontWeight = FontWeight.SemiBold))
    }
}

/** A screen with nothing to show: a title and a line of help. Wording rule: start with "Nothing" or "No". */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    val roles = LocalRoles.current
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(HvSpace.s16),
    ) {
        Text(title, style = HvType.title1.copy(fontWeight = FontWeight.Bold, color = roles.inkPrimary), textAlign = TextAlign.Center)
        Text(body, style = HvType.headline.copy(fontWeight = FontWeight.Normal, color = roles.inkSecondary), textAlign = TextAlign.Center)
    }
}
