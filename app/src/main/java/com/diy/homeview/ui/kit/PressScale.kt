package com.diy.homeview.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.HvMotion

/** The haptic a press fires when it completes (see [HvHaptics]): a light tick for toggles and choices, a firmer one for actions. */
enum class Haptic { None, Tick, Confirm }

/**
 * Press: the element shrinks to [pressedScale] while a finger is down and comes back to exactly 1.0 when it lifts.
 * Both springs are critically damped (HvMotion.pressDown / pressUp), so it never overshoots its resting size.
 * If [onClick] is null the element is not clickable. Clickable elements are announced as buttons ([role]).
 */
fun Modifier.pressScale(
    onClick: (() -> Unit)?,
    pressedScale: Float = HvMotion.pressedScale,
    /** What a screen reader says for a control that has no text of its own (an icon). */
    description: String? = null,
    role: Role? = Role.Button,
    haptic: Haptic = Haptic.None,
): Modifier = composed {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lite = !LocalAppSettings.current.blurEnabled
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) HvMotion.pressDown(lite) else HvMotion.pressUp(lite),
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = source,
                    indication = null,
                    role = role,
                    onClick = {
                        when (haptic) {
                            Haptic.Tick -> haptics.tick()
                            Haptic.Confirm -> haptics.confirm()
                            Haptic.None -> Unit
                        }
                        onClick()
                    },
                )
            } else {
                Modifier
            },
        )
}
