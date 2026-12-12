package com.diy.homeview.screens.home

import androidx.compose.animation.AnimatedVisibility
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.LocalFaceThumbnail
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvSpace
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.buds.BudPlace
import com.diy.homeview.data.buds.BudsState
import com.diy.homeview.data.buds.LocalBudsState
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.theme.HvType

/** Kept clear of the 3D at the bottom of the tile: the battery row and the tile's bottom padding. */
private val BatteryRowSpace = 88.dp

/** How far the contents rise as the face appears. */
private val EnterRise = 20.dp

/** The thin rule between battery numbers. */
private val DividerWidth = 1.5.dp
private val DividerHeight = 40.dp

/** The upright battery glyph beside each number. */
private val BatteryGlyphWidth = 16.dp
private val BatteryGlyphHeight = 26.dp

private fun BudPlace.out() = this == BudPlace.Wearing || this == BudPlace.Idle
private fun BudPlace.inCase() = this == BudPlace.InOpenCase || this == BudPlace.InClosedCase

/**
 * Galaxy Buds battery, after Samsung's case-open popup. Shows only what is happening:
 * - not connected (case shut, out of range): the name and "Not connected", no model, no numbers;
 * - connected, both buds in the case (case open): the case turns in; numbers Earbuds | Case;
 * - buds out: the bud(s) that are out turn in beside the case; numbers Left | Right | Case (or the one bud + Case).
 * The buds turn when the first bud comes out; a second bud taken out later turns in on its own. Nothing turns when a
 * bud goes back in.
 * Tapping the tile does nothing (it does not open the home screen either).
 */
@Composable
fun BudsTile(text: Color, textDim: Color, modifier: Modifier = Modifier) {
    val buds by LocalBudsState.current.collectAsState()
    val connected = buds?.connected == true

    val leftOut = connected && buds?.leftPlace?.out() == true
    val rightOut = connected && buds?.rightPlace?.out() == true
    // For the 3D, the last places seen even after the link drops, so the scene holds still while it fades out
    // (instead of the buds flying back into the case).
    val leftShown = buds?.leftPlace?.out() == true
    val rightShown = buds?.rightPlace?.out() == true
    val budsOut = remember(leftShown, rightShown) {
        buildSet { if (leftShown) add(Bud.Left); if (rightShown) add(Bud.Right) }
    }
    val lidClosed = buds?.leftPlace == BudPlace.InClosedCase || buds?.rightPlace == BudPlace.InClosedCase

    // Face appears: the contents fade in and rise about 20 dp, like the popup sheet.
    // A face thumbnail is drawn once into a picture, so it starts finished (and never starts the 3D below).
    val thumbnail = LocalFaceThumbnail.current
    val enter = remember { Animatable(if (thumbnail) 1f else 0f) }
    LaunchedEffect(Unit) { if (!thumbnail) enter.animateTo(1f, HvMotion.time(HvMotion.contentInMillis)) }

    // The 3D engine and model are set up on the main thread, so wait until a swipe onto this face has settled:
    // the setup then happens on a still screen instead of stuttering the swipe.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(HvMotion.contentInMillis.toLong())
        settled = true
    }

    // Bluetooth is asked for only here, when the user taps the tile (after a short explanation), never at app start.
    val context = androidx.compose.ui.platform.LocalContext.current
    val allowed = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    GlassTile(
        // Swallow taps so they don't reach the face (a tap on the face opens the home screen). Swipes still pass.
        modifier.pointerInput(allowed) {
            detectTapGestures { if (!allowed) ask.ask(com.diy.homeview.ui.kit.PermissionKind.Bluetooth) }
        },
    ) {
        // The 3D fills the whole tile above the battery row, behind the title, so the open lid can rise into the
        // empty space beside the name. Only while connected: after the lid shuts it fades out (one layer alpha, the
        // scene is not redrawn for it), and leaving composition frees the 3D engine.
        AnimatedVisibility(
            visible = connected && settled && !LocalFaceThumbnail.current,
            modifier = Modifier.fillMaxSize().padding(bottom = BatteryRowSpace),
            enter = EnterTransition.None, // the 3D view fades itself in once its first frame is drawn
            exit = fadeOut(HvMotion.time(HvMotion.contentOutMillis)),
        ) {
            BudsModel(
                budsOut = budsOut,
                lidClosed = lidClosed,
                caseTurnKey = 0,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = enter.value
                    translationY = (1f - enter.value) * EnterRise.toPx()
                }
                .padding(horizontal = HvSpace.s24, vertical = HvSpace.s24),
        ) {
            TileHeader(Glyph.Earbuds, buds?.name ?: stringResource(R.string.home_galaxy_buds))
            if (!connected) {
                Text(stringResource(if (allowed) R.string.home_not_connected else R.string.home_buds_allow), style = HvType.body.copy(color = textDim), maxLines = 1, modifier = Modifier.padding(top = HvSpace.s8))
            }
            Spacer(Modifier.weight(1f))
            val s = buds
            if (connected && s != null) BatteryRow(s, leftOut, rightOut, text, textDim)
        }
    }
}

@Composable
private fun BatteryRow(s: BudsState, leftOut: Boolean, rightOut: Boolean, text: Color, textDim: Color) {
    val left = stringResource(R.string.home_buds_left)
    val right = stringResource(R.string.home_buds_right)
    val earbuds = stringResource(R.string.home_buds_earbuds)
    val case = stringResource(R.string.home_buds_case)
    val items = buildList {
        when {
            leftOut && rightOut -> { add(left to s.left); add(right to s.right) }
            leftOut -> add(left to s.left)
            rightOut -> add(right to s.right)
            else -> add(earbuds to listOfNotNull(s.left, s.right).minOrNull())
        }
        // The case is always shown (its last known number while both buds are in your ears).
        if (s.case != null) add(case to s.case)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (label, pct) ->
            if (i > 0) Box(Modifier.width(DividerWidth).height(DividerHeight).background(textDim.copy(alpha = 0.6f)))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { BatteryItem(label, pct, text, textDim) }
        }
    }
}

@Composable
private fun BatteryItem(label: String, pct: Int?, text: Color, textDim: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BatteryGlyph(pct ?: 0, Modifier.size(width = BatteryGlyphWidth, height = BatteryGlyphHeight))
            Spacer(Modifier.width(HvSpace.s8))
            Text(if (pct == null) "--" else stringResource(R.string.home_percent, pct), style = HvType.title2.copy(color = text, fontWeight = FontWeight.Normal))
        }
        Text(label, style = HvType.body.copy(color = textDim))
    }
}

/** A small upright battery, filled green (orange at 20% and below), like Samsung's popup. */
@Composable
private fun BatteryGlyph(pct: Int, modifier: Modifier) {
    val roles = LocalRoles.current
    val fill = roles.accentFill(if (pct <= 20) Accent.Orange else Accent.Green)
    Canvas(modifier) {
        val capH = size.height * 0.12f
        val capW = size.width * 0.5f
        drawRoundRect(fill, Offset((size.width - capW) / 2, 0f), Size(capW, capH + 2f), CornerRadius(2f))
        val bodyTop = capH
        val bodyH = size.height - bodyTop
        drawRoundRect(fill.copy(alpha = 0.3f), Offset(0f, bodyTop), Size(size.width, bodyH), CornerRadius(4.dp.toPx()))
        val level = bodyH * (pct.coerceIn(0, 100) / 100f)
        drawRoundRect(fill, Offset(0f, bodyTop + bodyH - level), Size(size.width, level), CornerRadius(4.dp.toPx()))
    }
}
