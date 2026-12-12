package com.diy.homeview.screens.faces

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.PillButton
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.ScreenHeader
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.kit.overlayPanel
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.HvSpace

/** The room kept under every Clock thumbnail for the Customise pill, so nothing jumps when it appears. */
private val CustomiseRowHeight = 64.dp

/**
 * Face picker: one row per face, one thumbnail per look. Tap a thumbnail to choose it: the choice applies at once and the
 * picker stays open, and under a chosen Clock style a Customise button appears. Tap outside the thumbnails, Done or back to close. It sits on the same solid atmosphere as the home screen (the colour of the
 * face you are on) and, like every overlay, hides whatever is under it: see [FacesHost].
 */
@Composable
fun FacePicker(
    selectedFace: Int,
    onSelect: (face: FaceId, variant: Int) -> Unit,
    onClose: () -> Unit,
    onEditClock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val settings = LocalAppSettings.current
    val canvas = LocalCanvas.current
    val faces = FaceId.entries
    val current = faces[selectedFace.coerceIn(0, faces.lastIndex)]
    val base = faceBackdropColor(current, settings.variantOf(current.ordinal))

    // Four thumbnails across the width between the margins, in the real screen's shape.
    val side = canvas.side(HvDimens.contentMargin)
    val thumbWidth = (canvas.width - side * 2 - ThumbGap * 3) / 4
    val thumbHeight = thumbWidth * (canvas.height / canvas.width)

    ProvideScene(Scene(SceneKind.Atmosphere, Appearance.Dark, base)) {
        Box(
            modifier
                .fillMaxSize()
                .overlayPanel()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        ) {
            // Solid, so nothing under the picker shows through (and nothing under it needs to keep drawing).
            Atmosphere(base, Appearance.Dark)
            Column(Modifier.fillMaxSize().padding(top = HvLayout.headerTop), verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = side), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    ScreenHeader(stringResource(R.string.faces_title), stringResource(R.string.faces_choose_face))
                    PillButton(stringResource(R.string.faces_done), onClose)
                }
                faces.forEachIndexed { index, face ->
                    val isClock = face == FaceId.Clock
                    Column(verticalArrangement = Arrangement.spacedBy(HvSpace.s8)) {
                        TileHeader(
                            glyph = if (isClock) Glyph.Clock else Glyph.House,
                            title = stringResource(face.labelRes),
                            modifier = Modifier.padding(horizontal = side),
                        )
                        // The Clock row has more looks than fit, so it scrolls; the margins scroll with it.
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side),
                            horizontalArrangement = Arrangement.spacedBy(ThumbGap),
                        ) {
                            face.variantNameRes.forEachIndexed { variant, nameRes ->
                                val chosen = index == selectedFace &&
                                    variant == (if (isClock) settings.clockStyle else settings.variantOf(index))
                                FaceThumbnail(
                                    face = face,
                                    // A clock thumbnail shows each style in the colour that style last used.
                                    variant = if (isClock) ClockVariant.encode(variant, settings.clockSwatchOf(variant), settings.clockOptionsOf(variant)) else variant,
                                    caption = stringResource(nameRes),
                                    selected = chosen,
                                    onClick = { onSelect(face, variant) },
                                    width = thumbWidth,
                                    height = thumbHeight,
                                    // Only the Clock can be customised. Its button sits under the style that is in use, so you see
                                    // it the moment you pick a style. Every Clock thumbnail keeps the same room for it, so nothing jumps.
                                    footer = if (isClock) ({
                                        Box(Modifier.padding(top = HvSpace.s8).height(CustomiseRowHeight)) {
                                            if (chosen) PillButton(stringResource(R.string.faces_customise), onEditClock)
                                        }
                                    }) else null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A small glass pill with a label, used for "Done" on the clock editor. */
@Composable
internal fun EditPill(label: String, onClick: () -> Unit) = PillButton(label, onClick)

@Preview(widthDp = 1280, heightDp = 800, name = "Face picker")
@Composable
private fun FacePickerPreview() {
    HomeViewTheme { DesignCanvas { FacePicker(selectedFace = 0, onSelect = { _, _ -> }, onClose = {}, onEditClock = {}) } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Face picker S23")
@Composable
private fun FacePickerS23Preview() {
    HomeViewTheme { DesignCanvas { FacePicker(selectedFace = 0, onSelect = { _, _ -> }, onClose = {}, onEditClock = {}) } }
}
