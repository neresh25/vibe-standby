package com.diy.homeview.screens.faces

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.overlayPanel
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.kit.rememberNowMillis
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import com.diy.homeview.ui.kit.Haptic
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.PillButton
import com.diy.homeview.ui.kit.PillStyle
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.ScreenHeader
import com.diy.homeview.ui.theme.Appearance

/** The live preview is 400 dp tall and as wide as the screen's shape: 640 on the tablet, about 858 on the S23. */
private val PreviewHeight = 400.dp
private val StyleThumbWidth = 180.dp
private val ControlsWidth = 496.dp
private val SwatchSize = 50.dp

/** The numbers row has ten chips (white and the eight swatches), so they are a little smaller to fit the controls' width. */
private val NumbersSwatchSize = 42.dp
private val NumbersGap = HvSpace.s8
private val NumbersHeaderHeight = 64.dp

/** The smallest touch area of a colour chip; the drawn chip keeps its own size, centred in it. */
private val MinTouch = 48.dp

/** The numbers chips sit in [MinTouch] slots, so the slots are spaced closer to keep [NumbersGap] between the circles. */
private val NumbersSlotGap = NumbersGap - (MinTouch - NumbersSwatchSize)

/** A chip's 1 dp rim, and the chosen chip's ring with the small gap inside it. */
private val Rim = 1.dp
private val SelectedRing = 3.dp
private val RingGap = 5.dp
/** Where the preview and the controls start, under the header. The tallest controls (Shape) still end above the bottom edge. */
private val BodyTop = 176.dp

/**
 * [onUseFace] is shown as a "Use this face" button next to Done, only when the Clock is not the face on screen.
 * Edits the Clock face: pick a style and a colour and watch the real face change at the left. Both apply at
 * once and are remembered (each style keeps its own colour). Done (or back) closes it.
 */
@Composable
fun ClockEditor(onDone: () -> Unit, modifier: Modifier = Modifier, onUseFace: (() -> Unit)? = null) {
    BackHandler(onBack = onDone)
    val settings = LocalAppSettings.current
    val now = rememberNowMillis(live = true)
    val styles = ClockFaceStyle.entries
    val canvas = LocalCanvas.current
    val aspect = canvas.width / canvas.height
    val previewWidth = PreviewHeight * aspect
    // The tablet keeps the body at the left margin. A wide screen centres it and lines "Done" up with its right edge.
    val bodyWidth = previewWidth + HvSpace.s48 + ControlsWidth
    val sideMargin = if (canvas.isWide) (canvas.width - bodyWidth) / 2 else HvDimens.contentMargin

    // The same solid atmosphere and header as the face picker and the home screen.
    val base = faceBackdropColor(FaceId.Clock, settings.variantOf(FaceId.Clock.ordinal))
    ProvideScene(Scene(SceneKind.Atmosphere, Appearance.Dark, base)) {
    Box(
        modifier
            .fillMaxSize()
            .overlayPanel()
            // Swallow taps so they do not reach the face underneath.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        Atmosphere(base, Appearance.Dark)
        Row(
            Modifier.fillMaxWidth().padding(start = sideMargin, end = sideMargin, top = HvLayout.headerTop),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            ScreenHeader(stringResource(R.string.faces_title), stringResource(R.string.faces_face_clock))
            Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
                // Changes are kept as you make them. When the Clock is not the face on screen, "Use this face" puts it there.
                EditPill(stringResource(R.string.faces_done), onDone)
                if (onUseFace != null) PillButton(stringResource(R.string.faces_use_this_face), onUseFace, style = PillStyle.Filled)
            }
        }

        Row(
            // Pinned to the top, not centred: a style with more options makes the controls taller, and a centred block
            // would move the preview up and down whenever you change style.
            Modifier.align(Alignment.TopStart).padding(start = sideMargin, top = BodyTop),
            horizontalArrangement = Arrangement.spacedBy(HvSpace.s48),
        ) {
            // The real face at half size, live.
            val previewShape = RoundedCornerShape(HvRadius.inner)
            Box(
                Modifier
                    .size(previewWidth, PreviewHeight)
                    .clip(previewShape)
                    .border(Rim, LocalRoles.current.hairline, previewShape),
            ) {
                Box(
                    Modifier
                        .requiredSize(canvas.width, canvas.height)
                        .graphicsLayer {
                            val scale = previewWidth.toPx() / canvas.width.toPx()
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin.Center
                        },
                ) {
                    FaceContent(FaceId.Clock, settings.clockVariant(), now, widgets = settings.faceWidgetsMode)
                }
            }

            // Scrolls by itself when a style has many controls; the preview next to it never moves.
            Column(
                Modifier.width(ControlsWidth).verticalScroll(rememberScrollState()).padding(bottom = HvSpace.s32),
                verticalArrangement = Arrangement.spacedBy(HvSpace.s12),
            ) {
                Caption(stringResource(R.string.faces_caption_style))
                // One scrolling row of thumbnails, each in the colour and options that style last used.
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
                    for (style in styles) {
                        FaceThumbnail(
                            face = FaceId.Clock,
                            variant = ClockVariant.encode(style.ordinal, settings.clockSwatchOf(style.ordinal), settings.clockOptionsOf(style.ordinal)),
                            caption = stringResource(style.labelRes),
                            selected = style.ordinal == settings.clockStyle,
                            onClick = { settings.updateClockStyle(style.ordinal) },
                            width = StyleThumbWidth,
                            height = StyleThumbWidth / aspect,
                        )
                    }
                }
                // Every style has a background and a colour for its numbers. What the colour row means follows the background:
                // on Black it colours the numbers (nothing else is lit), on Colour it is the background.
                val options = ClockOptions.unpack(settings.clockOptionsOf(settings.clockStyle))
                Caption(stringResource(R.string.faces_caption_background))
                OptionRow(ClockOptions.BackgroundNameRes.map { stringResource(it) }, if (options.blackBackground) 0 else 1) {
                    settings.updateClockOptions(options.copy(blackBackground = it == 0))
                }
                Caption(stringResource(if (options.blackBackground) R.string.faces_caption_numbers else R.string.faces_caption_background_colour))
                Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
                    val current = settings.clockSwatchOf(settings.clockStyle)
                    ClockSwatches.forEachIndexed { index, swatch ->
                        Swatch(swatch.background, stringResource(swatch.nameRes), selected = index == current, onClick = { settings.updateClockSwatch(index) })
                    }
                }
                if (!options.blackBackground) {
                    // On a coloured background the numbers can have a colour of their own (none chosen = automatic).
                    // The row keeps the same height whether or not "Auto" is shown, so nothing below it moves.
                    Row(Modifier.fillMaxWidth().height(NumbersHeaderHeight), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Caption(stringResource(R.string.faces_caption_numbers))
                        if (options.numbers != ClockOptions.NumbersAuto) {
                            PillButton(stringResource(R.string.faces_auto), { settings.updateClockOptions(options.copy(numbers = ClockOptions.NumbersAuto)) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(NumbersSlotGap)) {
                        Swatch(Color.White, stringResource(R.string.faces_swatch_white), selected = options.numbers == ClockOptions.NumbersWhite, size = NumbersSwatchSize) {
                            settings.updateClockOptions(options.copy(numbers = ClockOptions.NumbersWhite))
                        }
                        ClockSwatches.forEachIndexed { index, swatch ->
                            Swatch(swatch.background, stringResource(swatch.nameRes), selected = options.numbers == index + 2, size = NumbersSwatchSize) {
                                settings.updateClockOptions(options.copy(numbers = index + 2))
                            }
                        }
                    }
                }
                Caption(stringResource(R.string.faces_caption_right_half))
                val widgetNames = listOf(R.string.faces_widgets_off, R.string.faces_widgets_calendar, R.string.faces_widgets_weather_calendar)
                OptionRow(widgetNames.map { stringResource(it) }, settings.faceWidgetsMode) { settings.updateFaceWidgetsMode(it) }
                if (ClockFaceStyle.entries[settings.clockStyle].usesOptions) {
                    Caption(stringResource(R.string.faces_caption_weight))
                    OptionRow(ClockOptions.WeightNameRes.map { stringResource(it) }, options.weight) { settings.updateClockOptions(options.copy(weight = it)) }
                    if (settings.clockStyle == ClockFaceStyle.Shape.ordinal) {
                        Caption(stringResource(R.string.faces_caption_shape))
                        OptionRow(ClockOptions.ShapeNameRes.map { stringResource(it) }, options.shape) { settings.updateClockOptions(options.copy(shape = it)) }
                    }
                }
            }
        }
    }
    }
}

/** A row of pill buttons; the chosen one is filled with the app's accent. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun OptionRow(names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // Wraps onto a second line when the labels are wider than the column (the text is bigger now).
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(HvSpace.s8),
        verticalArrangement = Arrangement.spacedBy(HvSpace.s8),
    ) {
        names.forEachIndexed { index, name ->
            PillButton(name, { onSelect(index) }, style = if (index == selected) PillStyle.Filled else PillStyle.Glass, haptic = Haptic.Tick)
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = HvType.eyebrow.copy(color = LocalRoles.current.inkSecondary))
}

/** A round colour chip. The chosen one has a white ring with a small gap. [description] is the colour's name, for a screen reader. */
@Composable
private fun Swatch(color: Color, description: String, selected: Boolean, size: Dp = SwatchSize, onClick: () -> Unit) {
    val roles = LocalRoles.current
    Box(
        Modifier
            .sizeIn(minWidth = MinTouch, minHeight = MinTouch)
            .pressScale(onClick = onClick, description = description, role = Role.RadioButton, haptic = Haptic.Tick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .border(if (selected) SelectedRing else 0.dp, if (selected) roles.selected else Color.Transparent, CircleShape)
                .padding(if (selected) RingGap else 0.dp)
                .clip(CircleShape)
                .background(color)
                .border(Rim, HvColors.glassEdge, CircleShape),
        )
    }
}
