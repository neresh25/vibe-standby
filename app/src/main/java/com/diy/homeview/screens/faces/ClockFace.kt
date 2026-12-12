package com.diy.homeview.screens.faces

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.kit.AnalogClock
import com.diy.homeview.ui.kit.ClockStyle
import com.diy.homeview.ui.kit.Emboss
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.faceAtmosphere
import com.diy.homeview.ui.kit.rememberUserScene
import com.diy.homeview.ui.kit.LocalSceneHosted
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.kit.HandStyle
import com.diy.homeview.ui.kit.NumeralStyle
import com.diy.homeview.ui.kit.fixedClockMillis
import com.diy.homeview.ui.kit.rememberToday
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.HvType
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/**
 * The ways the one Clock face can look. Order = order in the editor. [usesOptions] = has a weight (and the Shape style a
 * shape) to choose: Stacked, Shape and Outline. Every style has a background and a colour for its numbers.
 */
enum class ClockFaceStyle(@StringRes val labelRes: Int, val usesOptions: Boolean = false, val hasSecondHand: Boolean = false) {
    BigNumerals(R.string.faces_style_big_numerals, hasSecondHand = true),
    Embossed(R.string.faces_style_embossed, hasSecondHand = true),
    Minimal(R.string.faces_style_minimal, hasSecondHand = true),
    Digital(R.string.faces_style_digital),
    Stacked(R.string.faces_style_stacked, true),
    Shape(R.string.faces_style_shape, true),
    Outline(R.string.faces_style_outline, true),
}

/**
 * A background colour the user can pick. They are curated rather than a free colour wheel, so every
 * style looks designed on every one of them: the ink (numerals, hands) is derived from the background.
 * [name] is a stable key (compared in [ClockVariant.look]); [nameRes] is what a screen reader says.
 */
class ClockSwatch(val name: String, @StringRes val nameRes: Int, val background: Color, val accent: Color)

// Art, not UI colours: the clock swatch palette (backgrounds and second-hand accents) lives here and nowhere else.
val ClockSwatches = listOf(
    ClockSwatch("Green", R.string.faces_swatch_green, Color(0xFF4E9B6A), accent = Color(0xFFFFD60A)),
    ClockSwatch("Coral", R.string.faces_swatch_coral, Color(0xFFE5694A), accent = Color(0xFFFFE08A)),
    ClockSwatch("Blue", R.string.faces_swatch_blue, Color(0xFF3B6FD8), accent = HvColors.timerOrange),
    ClockSwatch("Pink", R.string.faces_swatch_pink, Color(0xFFE9BFC6), accent = Color(0xFFE0338F)),
    ClockSwatch("Sky", R.string.faces_swatch_sky, Color(0xFFBFD8F2), accent = Color(0xFF1E7BD8)),
    ClockSwatch("Sand", R.string.faces_swatch_sand, Color(0xFFEAD9BE), accent = Color(0xFFD2691E)),
    ClockSwatch("Graphite", R.string.faces_swatch_graphite, Color(0xFF3A3A3C), accent = HvColors.timerOrange),
    ClockSwatch("Black", R.string.faces_swatch_black, Color(0xFF000000), accent = HvColors.timerOrange), // true black: on OLED those pixels are off
)

/** One Int carries a style and a colour: `style * 16 + swatch`. It is what the face shows and what thumbnails take. */
object ClockVariant {
    fun encode(style: Int, swatch: Int, options: Int): Int = options * 256 + style * 16 + swatch
    fun style(variant: Int): ClockFaceStyle = ClockFaceStyle.entries[((variant / 16) % 16).coerceIn(0, ClockFaceStyle.entries.lastIndex)]
    fun swatch(variant: Int): ClockSwatch = ClockSwatches[(variant % 16).coerceIn(0, ClockSwatches.lastIndex)]
    fun options(variant: Int): ClockOptions = ClockOptions.unpack(variant / 256)

    /** The same style and colour on a black background (the colour moves to the numbers). */
    fun onBlack(variant: Int): Int = variant % 256 + options(variant).copy(blackBackground = true).pack() * 256

    /** What is painted behind the face: true black when the background is set to Black, otherwise the swatch. */
    fun background(variant: Int): Color = if (options(variant).blackBackground) Color.Black else swatch(variant).background

    /**
     * The colours a face is drawn with. On a Black background the swatch is the colour of the numbers (white for the two
     * dark swatches). On a Colour background the swatch is the background and the numbers are automatic (null: each style
     * derives them) unless a colour was chosen for them.
     */
    fun look(variant: Int): ClockLook {
        val s = swatch(variant)
        val o = options(variant)
        val numbers = when {
            o.blackBackground -> if (s.name == "Graphite" || s.name == "Black") Color.White else s.background
            else -> ClockOptions.numbersColour(o.numbers)
        }
        return ClockLook(background(variant), numbers, s.accent, blackMode = o.blackBackground)
    }
}

/** What a clock style is drawn with. [numbers] is null when the style should work its own numbers colour out. */
data class ClockLook(val background: Color, val numbers: Color?, val accent: Color, val blackMode: Boolean) {
    /** The colour of numbers, digits and small text. */
    val ink: Color get() = numbers ?: inkOn(background)
}

internal val Color.isDark get() = luminance() < 0.4f

/** Ink for hands and small text: white on dark backgrounds, near-black (the light scene's ink) on light ones. */
internal fun inkOn(background: Color): Color = if (background.isDark) HvRoles.Dark.inkPrimary else HvRoles.Light.inkPrimary

/**
 * The one Clock face. [variant] is a [ClockVariant]. Changing style or colour crossfades (a soft scale-in for the
 * new look), on top of a layer in the new background colour so the colour never dips while it blends.
 */
@Composable
fun ClockFace(variant: Int, timeMillis: () -> Long, modifier: Modifier = Modifier) {
    if (LocalSceneHosted.current) {
        ClockFaceBody(variant, timeMillis, modifier)
        return
    }
    // The face's colour is its scene: drawn by the shared backdrop, which crossfades it when the colour changes.
    val background = ClockVariant.background(variant)
    val appearance = if (background.isDark) Appearance.Dark else Appearance.Light
    val user = rememberUserScene(background, appearance, ambientKey = background) { drift -> FaceAmbient(background, appearance, drift) }
    ProvideScene(user.scene) {
        GlassBackdropHost(
            background = user.background,
            modifier = modifier,
            sceneKey = user.key,
        ) {
            ClockFaceBody(variant, timeMillis, Modifier)
        }
    }
}

/** A clock colour as an Ambient backdrop: the colour itself, with soft pools so glass has something to bend. */
@Composable
internal fun FaceAmbient(background: Color, appearance: Appearance, drift: Int = 0) {
    val look = remember(background) { faceAtmosphere(background) }
    Atmosphere(background, appearance, look = look, drift = drift)
}

/** The numbers and hands only; the colour behind them is the scene's (see [ClockFace]). */
@Composable
private fun ClockFaceBody(variant: Int, timeMillis: () -> Long, modifier: Modifier) {
    val lite = !LocalAppSettings.current.blurEnabled
    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = variant,
            transitionSpec = {
                (fadeIn(HvMotion.effect(lite)) + scaleIn(HvMotion.nav(lite), initialScale = HvMotion.contentScale))
                    .togetherWith(fadeOut(HvMotion.effect(lite)))
            },
            label = "clockStyle",
        ) { v ->
            val look = ClockVariant.look(v)
            Box(Modifier.fillMaxSize()) {
                when (ClockVariant.style(v)) {
                    ClockFaceStyle.BigNumerals -> BigNumeralsBody(look, timeMillis)
                    ClockFaceStyle.Embossed -> EmbossedBody(look, timeMillis)
                    ClockFaceStyle.Minimal -> MinimalBody(look, timeMillis)
                    ClockFaceStyle.Digital -> DigitalBody(look, timeMillis)
                    ClockFaceStyle.Stacked -> StackedBody(look, ClockVariant.options(v), timeMillis)
                    ClockFaceStyle.Shape -> ShapeBody(look, ClockVariant.options(v), timeMillis)
                    ClockFaceStyle.Outline -> OutlineBody(look, ClockVariant.options(v), timeMillis)
                }
            }
        }
    }
}

/** The Big numerals dial fills the full canvas height; the other analog dials are a little smaller. */
private val FullDialSize = HvDimens.designHeight
private val DialSize = 680.dp

// ---------------------------------------------------------------------------------------------------------------
// Big numerals

private fun bigNumeralsStyle(look: ClockLook): ClockStyle {
    val bg = look.background
    val lum = bg.luminance()
    // A colour chosen for the numbers is used as it is; otherwise they are a soft tone of the background.
    val numeral = look.numbers ?: when {
        lum < 0.08f -> lerp(bg, Color.White, 0.14f) // very dark: numerals a little lighter than the surface
        bg.isDark -> lerp(bg, Color.Black, 0.82f)
        else -> lerp(bg, Color.Black, 0.16f)
    }
    val hands = inkOn(bg)
    return ClockStyle(
        numerals = NumeralStyle(
            labels = mapOf(12 to "12", 3 to "3", 6 to "6", 9 to "9"),
            // Tall, narrow, medium-weight digits. The dial is 800 dp (radius 400), so 0.93 gives digits about 270 dp tall.
            sizeFraction = 0.93f,
            radiusFraction = 0.40f,
            // 3 and 9 sit further out than 12 and 6.
            radiusOverrides = mapOf(3 to 0.52f, 9 to 0.52f),
            color = numeral,
            weight = FontWeight.Medium,
            scaleX = 0.80f,
        ),
        hour = HandStyle(hands, widthFraction = 0.055f, lengthFraction = 0.46f),
        minute = HandStyle(hands, widthFraction = 0.055f, lengthFraction = 0.72f),
        second = HandStyle(hands, widthFraction = 0.009f, lengthFraction = 0.97f, tailFraction = 0.18f),
        capColor = hands,
    )
}

@Composable
private fun BigNumeralsBody(look: ClockLook, timeMillis: () -> Long) {
    val style = remember(look) { bigNumeralsStyle(look) }
    Box(Modifier.fillMaxSize()) {
        // The dial fills the full 800 dp height, as the numerals do.
        AnalogClock(timeMillis, style, Modifier.size(FullDialSize).align(Alignment.Center))
        DateLabel(look.ink.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Embossed

private fun embossedStyle(look: ClockLook): ClockStyle {
    val bg = look.background
    val dark = bg.isDark
    val hands = if (dark) Color.White.copy(alpha = 0.92f) else lerp(bg, Color.Black, 0.62f)
    return ClockStyle(
        numerals = NumeralStyle(
            labels = (1..12).associateWith { it.toString() },
            sizeFraction = 0.22f,
            radiusFraction = 0.80f,
            // Numerals are a touch off the surface, with a light edge up-left and a dark edge down-right.
            color = look.numbers ?: if (dark) lerp(bg, Color.White, 0.07f) else lerp(bg, Color.Black, 0.07f),
            weight = FontWeight.Bold,
            // On a Black background only the numbers light up: no glowing edge around them.
            emboss = if (look.blackMode) null else Emboss(
                light = Color.White.copy(alpha = if (dark) 0.22f else 0.85f),
                dark = Color.Black.copy(alpha = if (dark) 0.45f else 0.22f),
            ),
        ),
        // The hands are club-shaped: narrow at the pivot, fat with a rounded end at the tip.
        hour = HandStyle(hands, widthFraction = 0.032f, lengthFraction = 0.60f, tipWidthFraction = 0.075f),
        minute = HandStyle(hands, widthFraction = 0.032f, lengthFraction = 0.70f, tipWidthFraction = 0.075f),
        second = HandStyle(look.accent, widthFraction = 0.014f, lengthFraction = 0.86f, tailFraction = 0.10f),
        secondRing = true, // a bead at the pivot in the seconds colour
        capColor = hands, // small dot on top of the bead
        capRadiusFraction = 0.016f,
    )
}

@Composable
private fun EmbossedBody(look: ClockLook, timeMillis: () -> Long) {
    val style = remember(look) { embossedStyle(look) }
    Box(Modifier.fillMaxSize()) {
        AnalogClock(timeMillis, style, Modifier.size(DialSize).align(Alignment.Center))
        // The date, like every other clock style.
        DateLabel(look.ink.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Minimal: hairline ticks, no numerals

private fun minimalStyle(look: ClockLook): ClockStyle {
    // Minimal has no numbers: the setting colours its ticks and its hour and minute hands.
    val ink = look.ink
    return ClockStyle(
        ticks = true,
        tickColor = ink.copy(alpha = 0.7f),
        hour = HandStyle(ink, widthFraction = 0.030f, lengthFraction = 0.50f),
        minute = HandStyle(ink, widthFraction = 0.030f, lengthFraction = 0.78f),
        second = HandStyle(look.accent, widthFraction = 0.008f, lengthFraction = 0.90f, tailFraction = 0.12f),
        capColor = look.accent,
        capRadiusFraction = 0.022f,
    )
}

@Composable
private fun MinimalBody(look: ClockLook, timeMillis: () -> Long) {
    val style = remember(look) { minimalStyle(look) }
    Box(Modifier.fillMaxSize()) {
        AnalogClock(timeMillis, style, Modifier.size(DialSize).align(Alignment.Center))
        DateLabel(look.ink.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Digital: a huge thin time

@Composable
private fun DigitalBody(look: ClockLook, timeMillis: () -> Long) {
    // Only changes when the minute changes, so nothing recomposes between minutes.
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val text by remember(timeMillis, is24) { derivedStateOf { formatDigital(timeMillis(), is24) } }
    val ink = look.ink
    val base = HvType.clockStyle(HvType.numeralXL)
    // Upright the 800 dp canvas is narrower than the time at full size: the size shrinks until the widest time fits
    // ("00:00" sets it once, so the size never jumps from one minute to the next).
    val canvas = com.diy.homeview.ui.canvas.LocalCanvas.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val style = remember(base, canvas.width, density) {
        val room = with(density) { (canvas.width - HvDimens.contentMargin * 2).toPx() }
        val widest = measurer.measure("00:00", base).size.width.toFloat()
        if (widest <= room) base else base.copy(fontSize = base.fontSize * (room / widest))
    }
    Box(Modifier.fillMaxSize()) {
        Text(
            text,
            style = style.copy(color = ink),
            modifier = Modifier.align(Alignment.Center),
        )
        DateLabel(ink.copy(alpha = 0.75f), Modifier.align(dateCorner()))
    }
}

/** "H:mm" or "h:mm" by the phone's 12/24-hour setting; never an AM/PM marker on the big clock. */
private fun formatDigital(epochMillis: Long, is24: Boolean): String {
    val t = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
    val hour = if (is24) t.hour else if (t.hour % 12 == 0) 12 else t.hour % 12
    return "%d:%02d".format(hour, t.minute)
}

// ---------------------------------------------------------------------------------------------------------------

/** False while the clock is moved into the left half (FaceWidgets draws the date label itself, so it stays in the corner). */
internal val LocalClockDate = androidx.compose.runtime.compositionLocalOf { true }

/** Where the date sits: the bottom-left corner sideways, the top-left corner upright (Neresh, 2026-11-24). */
@Composable
internal fun dateCorner(): Alignment =
    if (com.diy.homeview.ui.canvas.LocalCanvas.current.isPortrait) Alignment.TopStart else Alignment.BottomStart

/** "SAT 14", small, in the [dateCorner]. */
@Composable
internal fun DateLabel(color: Color, modifier: Modifier = Modifier) {
    if (!LocalClockDate.current) return
    val canvas = com.diy.homeview.ui.canvas.LocalCanvas.current
    val today by rememberToday()
    val weekday = today.dayOfWeek.getDisplayName(DateTextStyle.SHORT, Locale.getDefault()).uppercase()
    Text(
        "$weekday ${today.dayOfMonth}",
        style = HvType.headline.copy(color = color),
        // Upright the date is at the top, clear of the camera hole.
        modifier = modifier.padding(
            start = HvDimens.gridMargin,
            end = HvDimens.gridMargin,
            top = canvas.top(HvDimens.gridMargin),
            bottom = HvDimens.gridMargin,
        ),
    )
}

/** The main colour of a Clock variant (the home screen paints its lite background from it). */
fun clockBackdropColor(variant: Int): Color = ClockVariant.background(variant)

@Preview(widthDp = 1280, heightDp = 800, name = "Clock big numerals green")
@Composable
private fun ClockBigPreview() {
    val t = fixedClockMillis(10, 9, 36)
    HomeViewTheme { DesignCanvas { ClockFace(ClockVariant.encode(0, 0, ClockOptions.defaultFor(0)), { t }) } }
}

@Preview(widthDp = 1280, heightDp = 800, name = "Clock digital graphite")
@Composable
private fun ClockDigitalPreview() {
    val t = fixedClockMillis(10, 9, 36)
    HomeViewTheme { DesignCanvas { ClockFace(ClockVariant.encode(3, 6, ClockOptions.defaultFor(3)), { t }) } }
}
