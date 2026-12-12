package com.diy.homeview.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/**
 * One choice out of a few, as a capsule of options with the chosen one raised (docs/DESIGN.md §6.1: "Subtle" glass, it
 * sits on a panel). Every option is at least 48 dp tall, announces itself as a radio button and says when it is chosen.
 */
@Composable
fun HvSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val roles = LocalRoles.current
    Row(
        modifier
            .clip(HvRadius.full)
            .background(roles.fillSubtle)
            .border(1.dp, roles.hairline, HvRadius.full)
            .padding(HvSpace.s4),
        horizontalArrangement = Arrangement.spacedBy(HvSpace.s4),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val fill by animateColorAsState(if (on) roles.selected else Color.Transparent, HvMotion.toggle(), label = "segment")
            val ink by animateColorAsState(if (on) roles.onSelected else roles.inkPrimary, HvMotion.toggle(), label = "segmentInk")
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        role = Role.RadioButton
                        this.selected = on
                    }
                    .pressScale(onClick = { if (!on) onSelect(i) })
                    .clip(HvRadius.full)
                    .background(fill)
                    .padding(horizontal = HvSpace.s24, vertical = HvSpace.s12),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = HvType.label.copy(color = ink))
            }
        }
    }
}
