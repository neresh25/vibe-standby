package com.diy.homeview.screens.faces

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.calendar.openAppSettings
import com.diy.homeview.data.calendar.upNextRows
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.BigNumber
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.rememberUserScene
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.WeatherIcon
import com.diy.homeview.ui.kit.rememberMinuteMillis
import com.diy.homeview.ui.kit.rememberToday
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

/** The widest a clock is drawn (the big analog dial), in dp. The left half scales it down to fit when it is narrower. */
private val ClockWidth = 800.dp

/** Below this canvas width there is no room for two halves: the clock stays alone and centred. */
private val MinSplitWidth = 1000.dp

private val VerticalMargin = HvSpace.s48

/** Upright: each card's height, the room kept for the date label at the top, and the gap above the cards. */
private val UprightCardHeight = 340.dp
private val UprightDateRoom = 120.dp
private val UprightClockGap = HvSpace.s32
private val CardGap = HvSpace.s24
private val HalfGap = HvSpace.s12

/** Off the spacing scale on purpose: the card's tile radius (36) minus this leaves an 8 dp inner radius for its content. */
private val CardPadding = 28.dp

/** The weather glyph beside the city name, and the glyph in each hourly column. */
private val CityIconSize = 46.dp
private val HourIconSize = 56.dp

/** The coloured bar beside an Up Next event: as tall as the title and time together. */
private val EventBarWidth = 6.dp
private val EventBarHeight = 74.dp

/** How far the cards wander from their spot, in dp each way (burn-in; one slow glide a minute, like the night clock). */
private const val DriftDp = 8f

/** The hourly strip only fits when the card is wide (the S23); on the tablet the card is the temperature alone. */
private val HourlyMinCardWidth = 600.dp
private val HourWidth = 118.dp
private const val HourCount = 3

/**
 * The cards' text takes the clock's own ink (the same colour as its numerals); the glass is the app's real liquid glass
 * ([GlassTile] over a [GlassBackdropHost]), light on a coloured clock and dark on a black one.
 */
@Immutable
private class WidgetLook(val ink: Color, val dim: Color, val appearance: Appearance)

private fun widgetLook(variant: Int): WidgetLook {
    val ink = ClockVariant.look(variant).ink
    return WidgetLook(ink, ink.copy(alpha = 0.90f), if (ink.isDark) Appearance.Light else Appearance.Dark)
}

/**
 * The Clock face with a right half: the clock moves into the left half (scaled down to fit when the screen is narrow)
 * and the right half holds cards of one size, stacked: [mode] 2 = weather above Up Next, 1 = Up Next alone (the same
 * size, centred). Picked in the Clock editor ([com.diy.homeview.dev.AppSettings.faceWidgetsMode]).
 *
 * Cheap on purpose: the clock is the same drawing as before, only moved and scaled by one graphics layer (it still
 * redraws as it did); the glass backdrop is static (the flat clock colour), the cards recompose when the weather, the
 * calendar or the minute changes, never per frame, and glide a few dp a minute for burn-in. Tapping a card opens its
 * app; a tap anywhere else is the face's own (home screen). The date label stays in the corner.
 */
@Composable
fun ClockWithWidgets(
    variant: Int,
    timeMillis: () -> Long,
    mode: Int,
    onOpenWeather: () -> Unit,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canvas = LocalCanvas.current
    if (!canvas.isPortrait && canvas.width < MinSplitWidth) {
        ClockFace(variant, timeMillis, modifier)
        return
    }
    val side = canvas.side(HvDimens.contentMargin)
    val upright = canvas.isPortrait
    // Sideways: the clock in the left half, the cards in the right half. Upright: the clock on top, the cards under it,
    // ending above the date label in the bottom corner.
    val regionWidth = if (upright) canvas.width - side * 2 else canvas.width / 2 - side - HalfGap
    val cardHeight = if (upright) UprightCardHeight else (HvDimens.designHeight - VerticalMargin * 2 - CardGap) / 2
    val cardsHeight = if (mode >= 2) cardHeight * 2 + CardGap else cardHeight
    val clockTop = canvas.top(VerticalMargin) + UprightDateRoom
    val clockRegionHeight = canvas.height - clockTop - VerticalMargin - cardsHeight - UprightClockGap
    val clockScale = if (upright) {
        minOf(regionWidth / ClockWidth, clockRegionHeight / ClockWidth, 1f)
    } else {
        (regionWidth / ClockWidth).coerceAtMost(1f)
    }
    // The clock's centre moves from the middle of the screen to the middle of its region.
    val shiftX = if (upright) 0.dp else side + regionWidth / 2 - canvas.width / 2
    val shiftY = if (upright) clockTop + clockRegionHeight / 2 - canvas.height / 2 else 0.dp
    val look = remember(variant) { widgetLook(variant) }
    val background = ClockVariant.background(variant)

    val minute = rememberMinuteMillis()
    val epochMinute = minute() / 60_000L
    val fx by animateFloatAsState(frac(epochMinute * 0.618034) * 2f - 1f, HvMotion.time(HvMotion.standbyGlideMillis), label = "wfx")
    val fy by animateFloatAsState(frac(epochMinute * 0.381966 + 0.3) * 2f - 1f, HvMotion.time(HvMotion.standbyGlideMillis), label = "wfy")

    val user = rememberUserScene(background, look.appearance, ambientKey = background) { drift -> FaceAmbient(background, look.appearance, drift) }
    ProvideScene(user.scene) {
        GlassBackdropHost(
            background = user.background,
            modifier = modifier.fillMaxSize(),
            sceneKey = user.key,
        ) {
            // The clock, moved and scaled as one layer. Its own background matches the one behind, so the edges never show.
            CompositionLocalProvider(LocalClockDate provides false) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = clockScale
                        scaleY = clockScale
                        translationX = shiftX.toPx()
                        translationY = shiftY.toPx()
                    },
                ) { ClockFace(variant, timeMillis, Modifier) }
            }
            DateLabel(ClockVariant.look(variant).ink.copy(alpha = 0.75f), Modifier.align(dateCorner()))

            Column(
                if (upright) {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = VerticalMargin)
                        .width(regionWidth)
                        .offset((fx * DriftDp).dp, (fy * DriftDp).dp)
                } else {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = side)
                        .width(regionWidth)
                        .fillMaxHeight()
                        .padding(vertical = VerticalMargin)
                        .offset((fx * DriftDp).dp, (fy * DriftDp).dp)
                },
                verticalArrangement = Arrangement.spacedBy(CardGap, Alignment.CenterVertically),
            ) {
                if (mode >= 2) WeatherCard(look, regionWidth, cardHeight, onOpenWeather)
                UpNextCard(look, regionWidth, cardHeight, onOpenCalendar)
            }
        }
    }
}

@Composable
private fun Card(width: Dp, height: Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    GlassTile(
        Modifier.size(width, height),
        shape = RoundedCornerShape(HvRadius.tile),
        onClick = onClick,
        liquid = true,
        tonal = false,
    ) {
        Box(Modifier.fillMaxSize().padding(CardPadding)) { content() }
    }
}

@Composable
private fun WeatherCard(look: WidgetLook, width: Dp, height: Dp, onClick: () -> Unit) {
    val settings = LocalAppSettings.current
    val weather by LocalAppData.current.weather.weather.collectAsState()
    Card(width, height, onClick) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
                    WeatherIcon(weather.condition, Modifier.size(CityIconSize), weather.isDay)
                    Text(
                        weather.city.uppercase(Locale.getDefault()),
                        style = HvType.cardEyebrow.copy(color = look.dim),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BigNumber(
                    "${settings.temp(weather.tempC)}°",
                    style = HvType.cardValue,
                    color = look.ink,
                )
                Column {
                    Text(
                        com.diy.homeview.screens.weather.conditionLabel(weather.condition),
                        style = HvType.cardSubtitle.copy(color = look.ink),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.faces_weather_high_low, settings.temp(weather.highC), settings.temp(weather.lowC)),
                        style = HvType.cardLabel.copy(color = look.dim),
                        maxLines = 1,
                    )
                }
            }
            if (width >= HourlyMinCardWidth && weather.hourly.isNotEmpty()) {
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    val hourLabel = com.diy.homeview.screens.weather.rememberHourLabel()
                    for (hour in weather.hourly.take(HourCount)) {
                        Column(
                            Modifier.width(HourWidth),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(HvSpace.s16),
                        ) {
                            Text(hourLabel(hour), style = HvType.cardLabel.copy(color = look.dim), maxLines = 1)
                            WeatherIcon(hour.condition, Modifier.size(HourIconSize), hour.isDay)
                            Text(
                                "${settings.temp(hour.tempC)}°",
                                style = HvType.cardValueSmall.copy(color = look.ink),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpNextCard(look: WidgetLook, width: Dp, height: Dp, onClick: () -> Unit) {
    val calendar = LocalAppData.current.calendar
    val context = LocalContext.current
    val today by rememberToday()
    val minute = rememberMinuteMillis()
    // Read the minute here, so a finished event drops off within a minute; the calendar's revision refreshes on any change.
    val rows = remember(today, calendar.revision, minute() / 60_000L) { upNextRows(calendar, today, LocalTime.now()).take(2) }
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val timeFormat = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "H:mm" else "h:mm a", Locale.getDefault()) }
    val hasAccess = calendar.hasAccess
    val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    Card(width, height, if (hasAccess) onClick else ({ ask.ask(com.diy.homeview.ui.kit.PermissionKind.Calendar) })) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
            Text(stringResource(R.string.faces_up_next), style = HvType.cardEyebrow.copy(color = look.dim), maxLines = 1)
            if (rows.isEmpty()) {
                Text(
                    stringResource(if (hasAccess) R.string.faces_nothing_scheduled else R.string.faces_allow_calendar),
                    style = HvType.cardTitle.copy(color = look.ink),
                )
            } else {
                val allDay = stringResource(R.string.faces_all_day)
                val private = com.diy.homeview.ui.display.LocalPrivacy.current.locked
                for (row in rows) {
                    val e = row.event
                    val whenText = if (e.allDay || e.start == null) allDay else e.start.format(timeFormat)
                    Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s16), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = EventBarWidth, height = EventBarHeight).clip(HvRadius.full).background(Color(e.color)))
                        Column {
                            Text(
                                if (private) stringResource(R.string.private_event) else e.title,
                                style = HvType.cardTitle.copy(color = look.ink),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (row.tomorrow) stringResource(R.string.faces_tomorrow_at, whenText) else whenText,
                                style = HvType.cardValueSmall.copy(color = look.dim),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun frac(v: Double): Float = (v - floor(v)).toFloat()
