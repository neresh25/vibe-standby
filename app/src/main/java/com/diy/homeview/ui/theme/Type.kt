package com.diy.homeview.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.diy.homeview.R

/**
 * Inter (variable font, OFL licence) in res/font/inter.ttf, which has two axes: weight (100-900) and optical size
 * (14-32). The optical-size axis changes letter shapes and spacing: small sizes are drawn wider and sturdier,
 * large sizes tighter and finer. Two cuts of the same file: [InterText] (opsz 18) for styles up to 26 sp,
 * [InterDisplay] (opsz 32) for 32 sp and above.
 */
@OptIn(ExperimentalTextApi::class)
private fun interFamily(opticalSize: Float) = FontFamily(
    listOf(100, 200, 300, 400, 500, 600, 700, 800, 900).map { w ->
        Font(
            resId = R.font.inter,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.Setting("opsz", opticalSize)),
        )
    },
)

val InterText = interFamily(18f)
val InterDisplay = interFamily(32f)

/**
 * The only text styles. Sizes are design sp (= design dp, see DesignCanvas); 16 sp is the floor because the screen
 * is read from across a room. Every style uses tabular figures ("tnum") so a number never shifts sideways when it
 * changes. Clock-like text uses "tnum, case" (the colon sits at digit mid-height): see [HvType.clockStyle].
 * Weight and colour may be changed with .copy(); size, tracking and family should not be.
 */
/**
 * One scale for all running text (not the huge numerals): every heading, label and caption is this much bigger than its
 * base size, so the hierarchy stays exactly the same but it reads from a desk or across a room (Neresh, 2026-11-21:
 * "I have to squint to read everything"). Change this one number to resize the whole app.
 */
private const val TextScale = 1.3f

object HvType {
    private const val TABULAR = "tnum"
    private const val CLOCK = "tnum, case"

    private fun numeral(sp: Int, weight: Int, tracking: Double) = TextStyle(
        fontFamily = InterDisplay,
        // No colour here: text takes the scene's ink (LocalContentColor, set from the colour roles), so a style is
        // right on dark, light and night scenes without the caller remembering to colour it.
        color = Color.Unspecified,
        fontSize = sp.sp,
        fontWeight = FontWeight(weight),
        letterSpacing = tracking.em,
        lineHeight = sp.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        fontFeatureSettings = TABULAR,
    )

    private fun display(sp: Int, weight: Int, tracking: Double) = TextStyle(
        fontFamily = InterDisplay,
        // No colour here: text takes the scene's ink (LocalContentColor, set from the colour roles), so a style is
        // right on dark, light and night scenes without the caller remembering to colour it.
        color = Color.Unspecified,
        fontSize = (sp * TextScale).sp,
        fontWeight = FontWeight(weight),
        letterSpacing = tracking.em,
        fontFeatureSettings = TABULAR,
    )

    private fun text(sp: Int, weight: Int, tracking: Double) = TextStyle(
        fontFamily = InterText,
        // No colour here: text takes the scene's ink (LocalContentColor, set from the colour roles), so a style is
        // right on dark, light and night scenes without the caller remembering to colour it.
        color = Color.Unspecified,
        fontSize = (sp * TextScale).sp,
        fontWeight = FontWeight(weight),
        letterSpacing = tracking.em,
        fontFeatureSettings = TABULAR,
    )

    // Tracking and sizes are starting values (G): tune on a real screen at the same height.
    val numeralXL = numeral(400, 200, -0.04)
    val numeralL = numeral(256, 500, -0.04)
    val numeralM = numeral(168, 600, -0.035)
    val numeralS = numeral(88, 500, -0.03)
    val display = display(56, 700, -0.025)
    val title1 = display(40, 600, -0.02)
    val lyric = display(44, 700, -0.02).copy(lineHeight = (56 * TextScale).sp)
    val title2 = display(32, 600, -0.015)
    val headline = text(26, 600, -0.01)
    val body = text(22, 400, 0.0)
    val label = text(20, 600, 0.0)
    val caption = text(18, 500, 0.01)
    val micro = text(16, 500, 0.02)

    /**
     * Small-caps heading above a title or group ("FORECAST", "UP NEXT", the Calendar year). The caller upper-cases the
     * text. One tracking value for every eyebrow in the app. [eyebrowCompact] is the same style at the 16 sp floor,
     * for narrow column heads (weekday letters).
     */
    val eyebrow = text(18, 600, 0.08)
    val eyebrowCompact = text(16, 600, 0.08)

    // Face cards (the weather and Up Next cards beside the clock): read from across a room, so nothing under 30 sp
    // (Neresh, 2026-11-21). Fixed sizes: these are not scaled by TextScale again.
    private fun card(sp: Int, weight: Int, tracking: Double, display: Boolean = false) = TextStyle(
        fontFamily = if (display) InterDisplay else InterText,
        color = Color.Unspecified,
        fontSize = sp.sp,
        lineHeight = (sp * 1.18f).sp,
        fontWeight = FontWeight(weight),
        letterSpacing = tracking.em,
        fontFeatureSettings = TABULAR,
    )

    /** The big number on a face card (the temperature). */
    val cardValue = numeral(124, 500, -0.035)
    /** Small-caps heading on a face card ("COLOMBO", "UP NEXT"). The caller upper-cases the text. */
    val cardEyebrow = card(30, 700, 0.08)
    /** An event title on a face card. */
    val cardTitle = card(38, 600, -0.01, display = true)
    /** A condition or a secondary title on a face card ("Sunny"). */
    val cardSubtitle = card(34, 600, -0.01, display = true)
    /** A value on a face card (an event time, an hourly temperature). */
    val cardValueSmall = card(32, 600, 0.0)
    /** A label on a face card (H/L, an hour). */
    val cardLabel = card(30, 500, 0.0)

    /** Same style with the colon at digit mid-height, for "10:56" and "-0:59". */
    fun clockStyle(base: TextStyle): TextStyle = base.copy(fontFeatureSettings = CLOCK)
}

/** Rubik (variable font, OFL licence, github.com/google/fonts) in res/font/rubik.ttf. Used by the Samsung-style clock faces. */
@OptIn(ExperimentalTextApi::class)
val RubikFamily = FontFamily(
    listOf(300, 400, 500, 600, 700, 800, 900).map { w ->
        Font(resId = R.font.rubik, weight = FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)
