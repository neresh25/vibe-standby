package com.diy.homeview.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRadius

/**
 * The app's on / off switch (replaces Material's [androidx.compose.material3.Switch], which does not follow the scene's
 * colour roles). A 64 x 36 capsule inside a 72 x 48 hit area, a white thumb that slides on the shared `toggle` spring, the
 * accent colour when on and a neutral fill when off. Announced as a switch with its state; a light tick when it flips.
 */
@Composable
fun HvSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val roles = LocalRoles.current
    val lite = !LocalAppSettings.current.blurEnabled
    val haptics = rememberHaptics()
    val progress by animateFloatAsState(if (checked) 1f else 0f, HvMotion.toggle(lite), label = "switch")
    val track = lerp(roles.fillStrong, roles.accentFill(Accent.Orange), progress)
    Box(
        modifier
            .size(width = 72.dp, height = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = {
                    haptics.tick()
                    onChange(it)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 64.dp, height = 36.dp).clip(HvRadius.full).background(track)) {
            Box(
                Modifier
                    .offset(x = (4f + 28f * progress).dp, y = 4.dp)
                    .size(28.dp)
                    .background(Color.White, CircleShape),
            )
        }
    }
}
