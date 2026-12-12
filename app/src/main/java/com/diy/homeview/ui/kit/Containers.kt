package com.diy.homeview.ui.kit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/**
 * A centred panel over a dimmed scrim (the queue, the output devices, a future dialog). Tap outside or press back to
 * close; there is no close button. Nearly solid, so the screen behind never shows through the text. Use inside an
 * [OverlayHost], which supplies the open and close motion.
 */
@Composable
fun Sheet(
    title: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 560.dp,
    maxHeight: Dp = 620.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    val roles = LocalRoles.current
    Box(
        Modifier
            .fillMaxSize()
            .hvScrim()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(HvRadius.tile)
        Column(
            modifier
                .overlayPanel()
                .width(width)
                .heightIn(max = maxHeight)
                .hvShadow(HvElevation.level3, shape)
                .background(roles.surfaceSheet, shape)
                .border(1.dp, roles.fillStrong, shape)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(HvSpace.s32),
        ) {
            if (title != null) Text(title, style = HvType.title2.copy(color = roles.inkPrimary), modifier = Modifier.padding(bottom = HvSpace.s12))
            content()
        }
    }
}

/**
 * One row of a list: an optional leading slot, a title over an optional detail, and a trailing slot. [selected] adds a
 * check mark and is announced as selected. At least 48 dp tall.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val roles = LocalRoles.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.pressScale(onClick, haptic = Haptic.Tick) else Modifier)
            .padding(vertical = HvSpace.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HvSpace.s16),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = HvType.headline.copy(color = roles.inkPrimary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(
                    detail,
                    style = HvType.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, color = roles.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
        if (selected) GlyphIcon(Glyph.Check, Modifier.semantics { contentDescription = "Selected" }, size = 28.dp, tint = roles.inkPrimary)
    }
}

/** A static block where content will arrive, in the content's final shape so nothing jumps. No shimmer: it would cost battery. */
@Composable
fun Placeholder(modifier: Modifier = Modifier, width: Dp = 200.dp, height: Dp = 20.dp) {
    Box(modifier.size(width, height).clip(HvRadius.full).background(LocalRoles.current.fillSubtle))
}

/** The header of an app screen: a small-caps line, a title and an optional line under it. */
@Composable
fun ScreenHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val roles = LocalRoles.current
    Column(modifier) {
        Text(eyebrow.uppercase(), style = HvType.eyebrow.copy(color = roles.inkSecondary))
        Text(title, style = HvType.display.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = roles.inkPrimary))
        if (subtitle != null) Text(subtitle, style = HvType.body.copy(color = roles.inkSecondary))
    }
}
