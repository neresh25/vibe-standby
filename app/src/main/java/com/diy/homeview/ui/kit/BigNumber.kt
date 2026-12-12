package com.diy.homeview.ui.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvType

/**
 * Huge numerals ("68", "1", "31°"). [style] is a numeral token (HvType.numeralXL / L / M / S): size, tracking, tabular
 * figures and the right optical-size cut all come from it. Line height equals the font size and the font padding is trimmed.
 * With [roll] the number slides out and in when it changes (up when it grows, down when it shrinks).
 * Lite mode changes instantly.
 */
@Composable
fun BigNumber(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = HvType.numeralL,
    color: Color = HvColors.textPrimary,
    weight: FontWeight? = null,
    roll: Boolean = false,
) {
    val resolved = style.copy(color = color, fontWeight = weight ?: style.fontWeight)
    val lite = !LocalAppSettings.current.blurEnabled
    if (!roll || lite) {
        Text(text = text, modifier = modifier, maxLines = 1, softWrap = false, style = resolved)
        return
    }
    val travel = with(LocalDensity.current) { 24.dp.roundToPx() }
    val slide: FiniteAnimationSpec<IntOffset> = HvMotion.effect()
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            val up = (targetState.filter { it.isDigit() }.toIntOrNull() ?: 0) >= (initialState.filter { it.isDigit() }.toIntOrNull() ?: 0)
            val sign = if (up) 1 else -1
            (slideInVertically(slide) { sign * travel } + fadeIn(HvMotion.effect())) togetherWith
                (slideOutVertically(slide) { -sign * travel } + fadeOut(HvMotion.effect()))
        },
        label = "bigNumberRoll",
    ) { shown ->
        Text(text = shown, maxLines = 1, softWrap = false, style = resolved)
    }
}
