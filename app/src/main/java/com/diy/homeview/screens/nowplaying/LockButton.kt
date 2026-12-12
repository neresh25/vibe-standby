package com.diy.homeview.screens.nowplaying

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.rememberHaptics
import androidx.compose.ui.res.stringResource
import com.diy.homeview.R
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.theme.HvMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * "Stay on Now Playing" lock: a round glass button like the others on the screen. Locking fills it with water in the
 * artwork's colour that rises with a settling slosh while the shackle snaps shut; unlocking drains it and pops the
 * shackle open. The wave only runs during the ~0.8 s change. At rest nothing animates, so it costs no frames.
 */
@Composable
fun LockButton(
    locked: Boolean,
    onToggle: () -> Unit,
    water: Color,
    modifier: Modifier = Modifier,
    size: Dp = LockButtonSize,
) {
    val haptics = rememberHaptics()
    val roles = LocalRoles.current
    val description = stringResource(if (locked) R.string.np_unlock else R.string.np_lock)
    val fill = remember { Animatable(if (locked) 1f else 0f) }
    val phase = remember { Animatable(0f) }
    val bounce = remember { Animatable(1f) }
    val lite = HvMotion.liteMode

    LaunchedEffect(locked) {
        val target = if (locked) 1f else 0f
        if (fill.value == target) return@LaunchedEffect
        if (lite) {
            fill.animateTo(target, HvMotion.toggle())
            return@LaunchedEffect
        }
        coroutineScope {
            launch { phase.animateTo(phase.value + (2 * PI).toFloat() * 2f, HvMotion.spinOnce(HvMotion.lockSpinMillis)) }
            launch { bounce.snapTo(0.78f); bounce.animateTo(1f, HvMotion.lockBounce()) }
            // Underdamped on purpose: the level overshoots a little and settles, like water.
            fill.animateTo(target, HvMotion.lockFill())
        }
    }

    GlassTile(
        modifier
            .size(size)
            .semantics { contentDescription = description },
        shape = CircleShape,
        onClick = {
            haptics.confirm()
            onToggle()
        },
        level = HvElevation.level2,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val level = fill.value
            if (level <= 0.001f) return@Canvas
            val w = this.size.width
            val h = this.size.height
            // 0 at both ends, biggest mid-fill: the surface calms as the glass fills or empties.
            val amp = if (lite) 0f else h * 0.09f * (4f * level.coerceIn(0f, 1f) * (1f - level.coerceIn(0f, 1f)) + 0.15f)
            val top = h * (1f - level.coerceIn(0f, 1.04f) * 1.12f)
            val wave = Path().apply {
                moveTo(0f, h)
                lineTo(0f, top)
                var x = 0f
                while (x <= w) {
                    lineTo(x, top + amp * sin(x / w * 2f * PI.toFloat() * 1.3f + phase.value))
                    x += 3f
                }
                lineTo(w, top)
                lineTo(w, h)
                close()
            }
            val round = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, this@Canvas.size)) }
            clipPath(round) { drawPath(wave, water.copy(alpha = 0.92f)) }
        }
        Box(Modifier.align(Alignment.Center).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }) {
            GlyphIcon(
                if (locked) Glyph.LockClosed else Glyph.LockOpen,
                size = size * 0.5f,
                // White on the water whatever the scene ink, since the water is the artwork's colour.
                tint = lerp(roles.inkPrimary, Color.White, fill.value.coerceIn(0f, 1f)),
            )
        }
    }
}

/** Same size as the other round glass buttons on the screen. */
private val LockButtonSize = 56.dp
