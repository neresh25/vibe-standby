package com.diy.homeview.screens.onboarding

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.ui.kit.Glass
import com.diy.homeview.ui.kit.GlassSurface
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.PillButton
import com.diy.homeview.ui.kit.PillStyle
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/** The welcome card never gets wider than this, so lines stay short enough to read at a glance. */
private val CardWidth = 880.dp
private val PageDot = 10.dp

/**
 * First run (docs/DESIGN.md §9): three glass cards over the app's backdrop, before the face is used. It asks for nothing;
 * it explains the gestures, how Vibe can start by itself while charging, and that permissions are asked only when needed.
 * Back goes to the previous card; Skip and Start both finish it for good ([onDone]).
 */
@Composable
fun Onboarding(onDone: () -> Unit, modifier: Modifier = Modifier) {
    var page by remember { mutableIntStateOf(0) }
    val last = 2
    BackHandler(enabled = page > 0) { page-- }
    Box(
        modifier
            .fillMaxSize()
            .background(LocalRoles.current.surfaceLow.copy(alpha = 0.35f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(Modifier.widthIn(max = CardWidth).fillMaxWidth().padding(HvSpace.s32), variant = Glass.Prominent) {
            Column(Modifier.padding(HvSpace.s48), verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        (fadeIn(HvMotion.effect()) + scaleIn(HvMotion.nav(), initialScale = HvMotion.contentScale))
                            .togetherWith(fadeOut(HvMotion.effect()))
                    },
                    label = "onboarding",
                ) { p -> Page(p) }

                Spacer(Modifier.height(HvSpace.s16))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dots(page, last + 1, Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
                        if (page < last) PillButton(stringResource(R.string.onboarding_skip), onDone, style = PillStyle.Tonal)
                        if (page < last) {
                            PillButton(stringResource(R.string.onboarding_next), { page++ }, style = PillStyle.Filled)
                        } else {
                            PillButton(stringResource(R.string.onboarding_start), onDone, style = PillStyle.Filled)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(page: Int) {
    val roles = LocalRoles.current
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
        val (glyph, title, body) = when (page) {
            0 -> Triple(Glyph.Clock, R.string.onboarding_welcome_title, R.string.onboarding_welcome_body)
            1 -> Triple(Glyph.Sun, R.string.onboarding_charge_title, R.string.onboarding_charge_body)
            else -> Triple(Glyph.Check, R.string.onboarding_done_title, R.string.onboarding_done_body)
        }
        GlyphIcon(glyph, size = 56.dp, tint = roles.inkPrimary)
        Text(stringResource(title), style = HvType.title1.copy(color = roles.inkPrimary))
        Text(stringResource(body), style = HvType.body.copy(color = roles.inkSecondary))
        if (page == 1) {
            Row {
                PillButton(
                    stringResource(R.string.settings_start_open),
                    {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    style = PillStyle.Tonal,
                )
            }
            Text(stringResource(R.string.settings_start_oem_hint), style = HvType.caption.copy(color = roles.inkSecondary))
        }
    }
}

@Composable
private fun Dots(current: Int, count: Int, modifier: Modifier) {
    val roles = LocalRoles.current
    val label = stringResource(R.string.onboarding_step, current + 1, count)
    Row(modifier.semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(HvSpace.s8)) {
        repeat(count) { i ->
            Box(
                Modifier
                    .size(PageDot)
                    .clip(CircleShape)
                    .background(if (i == current) roles.inkPrimary else roles.fillStrong),
            )
        }
    }
}
