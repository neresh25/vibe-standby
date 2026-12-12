package com.diy.homeview.screens.weather

import androidx.compose.animation.AnimatedContent
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.ProvideScene
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.weather.DayForecast
import com.diy.homeview.data.weather.HourForecast
import com.diy.homeview.data.weather.WeatherCondition
import com.diy.homeview.data.weather.WeatherSnapshot
import com.diy.homeview.dev.AppSettings
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.WeatherIcon
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.kit.rememberTimeText
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import com.diy.homeview.R
import android.text.format.DateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import com.diy.homeview.ui.kit.Haptic

// Inks for text on the bright sky, kept on purpose: Dim (85%) and Dimmer (60%) are brighter than the nearest roles
// (inkSecondary 70%, inkTertiary 50%) by more than the 5% a swap may change, and the sky needs the extra contrast.
private val Dim = Color(0xD9FFFFFF)
private val Dimmer = Color(0x99FFFFFF)

/** The chance of rain under each hour: a pale rain blue, the only coloured text on the screen. */
private val RainBlue = Color(0xFFCDEFFF)

/** The shade laid over the sky so white text reads on bright clouds: art, not UI colour. */
private object SkyShade {
    val left = Color(0x47000000)
    val top = Color(0x26000000)
}

/**
 * The hero temperature: numeralL's face and tracking, cut down to 216 sp and ExtraLight, so it reads as one big light
 * number beside the forecast panel. DESIGN.md §3 plans numeralM here; kept as is for now.
 */
private val HeroTempStyle: TextStyle = HvType.numeralL.copy(fontSize = 216.sp, lineHeight = 216.sp, fontWeight = FontWeight.ExtraLight)

/** Pulls the big number left so its first digit, not its side bearing, lines up with the city name. */
private val HeroOpticalNudge = 8.dp

private val WeatherIconSize = 40.dp
private val StatTileHeight = 104.dp
private val StatGlyphSize = 34.dp
private val DayIconSize = 38.dp
private val ThumbRimWidth = 1.dp

/**
 * Weather (landscape) on a live shader sky with real-looking clouds.
 * - Left: city and time, a big light temperature, the condition and high / low, then four liquid-glass stat tiles
 *   (rain soon or sunset, wind, humidity, AQI).
 * - Right: a liquid-glass forecast panel. A one-line summary of the chosen day, the next seven days as a strip with
 *   a sliding thumb (tap one to choose it), and that day hour by hour: time, icon, a temperature curve and the
 *   chance of rain. The hours scroll sideways, so every hour of any coming day can be seen.
 * Data is live from Open-Meteo, or sample data in sample mode.
 */
@Composable
fun WeatherScreen(modifier: Modifier = Modifier) {
    val repo = LocalAppData.current.weather
    val weather by repo.weather.collectAsState()
    val settings = LocalAppSettings.current
    // First visit (D19): explain and ask for approximate location once. Afterwards the button by the town name asks.
    val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!repo.locationAllowed && !settings.locationAsked) {
            settings.markLocationAsked()
            ask.ask(com.diy.homeview.ui.kit.PermissionKind.Location)
        }
    }
    val time by rememberTimeText()
    val side = LocalCanvas.current.side(HvDimens.contentMargin)
    var dayIndex by remember { mutableIntStateOf(0) }
    val days = weather.daily
    val index = dayIndex.coerceIn(0, (days.size - 1).coerceAtLeast(0))

    val tint = skyColors(weather.condition, weather.isDay).first
    ProvideScene(Scene(SceneKind.Live, Appearance.Dark, tint)) {
        GlassBackdropHost(
            background = {
                Box(Modifier.fillMaxSize()) {
                    WeatherSky(weather.condition, weather.isDay)
                    // A soft shade on the left and at the top so white text reads on bright clouds.
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Brush.horizontalGradient(0f to SkyShade.left, 0.45f to Color.Transparent, endX = size.width))
                        drawRect(Brush.verticalGradient(0f to SkyShade.top, 0.3f to Color.Transparent))
                    }
                }
            },
            modifier = modifier,
            live = true,
            sceneKey = "weather-${weather.condition}-${weather.isDay}",
        ) {
            val canvas = LocalCanvas.current
            if (canvas.isPortrait) {
                UprightWeather(weather, settings, days, index, onPick = { dayIndex = it })
            } else {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = side, vertical = HvDimens.contentMargin),
                    horizontalArrangement = Arrangement.spacedBy(HvSpace.s32),
                ) {
                    NowColumn(weather, time, settings, Modifier.width(NowWidth).fillMaxHeight().staggerIn(0))
                    if (days.isNotEmpty()) {
                        ForecastPanel(days, index, settings, onPick = { dayIndex = it }, modifier = Modifier.weight(1f).fillMaxHeight().staggerIn(1))
                    }
                }
            }
        }
    }
}

private val NowWidth = 432.dp

// ---------------------------------------------------------------------------------------------------------------
// Upright (Neresh, 2026-11-24: the stacked landscape layout was "cluttered, hard to understand")

/** Upright card heights and the day list's columns. */
private val UprightHourlyHeight = 470.dp
private val UprightDayRowHeight = 64.dp
private val UprightDayNameWidth = 128.dp
private val UprightTempWidth = 64.dp
private val UprightRangeHeight = 6.dp

/**
 * Upright Weather, the way phones show it: one thing per block, read top to bottom.
 * 1. A centred header: city, the big temperature, the condition, high and low.
 * 2. Hourly: one line saying what the chosen day brings, then the hours (scroll sideways).
 * 3. The next days as a list: day, icon, low, a bar from low to high, high. Tap a day to see its hours above.
 * 4. One row of four facts: rain soon (or sunset), wind, humidity, air quality.
 */
@Composable
private fun UprightWeather(weather: WeatherSnapshot, settings: AppSettings, days: List<DayForecast>, index: Int, onPick: (Int) -> Unit) {
    val canvas = LocalCanvas.current
    val side = canvas.side(HvDimens.contentMargin)
    val roles = LocalRoles.current
    val formats = rememberTimeFormats()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = side)
            .padding(top = canvas.top(HvDimens.contentMargin), bottom = com.diy.homeview.ui.theme.HvLayout.backBand + HvSpace.s24),
        verticalArrangement = Arrangement.spacedBy(HvSpace.s24),
    ) {
        // 1. Header
        Column(Modifier.fillMaxWidth().staggerIn(0), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                weather.city,
                style = HvType.title1.copy(fontWeight = FontWeight.Bold),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            UseLocationButton(Modifier.padding(top = HvSpace.s8))
            Text("${settings.temp(weather.tempC)}°", style = HeroTempStyle.copy(color = roles.inkPrimary))
            Text(conditionLabel(weather.condition), style = HvType.title2)
            Text(
                stringResource(R.string.weather_high_low, settings.temp(weather.highC), settings.temp(weather.lowC)),
                style = HvType.headline.copy(color = Dim, fontWeight = FontWeight.Normal),
            )
        }

        if (days.isNotEmpty()) {
            val day = days[index]
            val isToday = index == 0
            // 2. Hourly
            GlassTile(
                Modifier.fillMaxWidth().height(UprightHourlyHeight).staggerIn(1),
                shape = RoundedCornerShape(HvRadius.tile),
                level = HvElevation.level3,
                liquid = true,
            ) {
                Column(Modifier.fillMaxSize().padding(HvSpace.s24)) {
                    Text(
                        summary(day, isToday, settings, formats.hour),
                        style = HvType.body.copy(color = Dim),
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(HvSpace.s16))
                    // Late in the evening today has only a few hours left, so it runs on into tomorrow's first hours.
                    val hours = if (isToday && day.hours.size < 12 && days.size > 1) {
                        day.hours + days[1].hours.take(12 - day.hours.size)
                    } else {
                        day.hours
                    }
                    key(index) {
                        HourlyChart(
                            hours,
                            firstHour = firstHourOf(day, isToday),
                            startsNow = isToday && day.hours.isNotEmpty(),
                            hourFormat = formats.hour,
                            settings = settings,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }
            }

            // 3. The next days
            GlassTile(
                Modifier.fillMaxWidth().staggerIn(2),
                shape = RoundedCornerShape(HvRadius.tile),
                level = HvElevation.level3,
                liquid = true,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = HvSpace.s16, vertical = HvSpace.s16)) {
                    Text(
                        stringResource(R.string.weather_forecast).uppercase(),
                        style = HvType.eyebrow.copy(color = roles.inkSecondary),
                        modifier = Modifier.padding(start = HvSpace.s8, bottom = HvSpace.s8),
                    )
                    val lowest = days.minOf { settings.temp(it.lowC) }
                    val highest = days.maxOf { settings.temp(it.highC) }
                    val today = stringResource(R.string.weather_today)
                    days.forEachIndexed { i, d ->
                        UprightDayRow(
                            name = if (i == 0) today else d.label,
                            day = d,
                            low = settings.temp(d.lowC),
                            high = settings.temp(d.highC),
                            lowest = lowest,
                            highest = highest,
                            selected = i == index,
                            onClick = { onPick(i) },
                        )
                    }
                }
            }
        }

        // 4. Four facts in one row
        GlassTile(
            Modifier.fillMaxWidth().staggerIn(3),
            shape = RoundedCornerShape(HvRadius.tile),
            level = HvElevation.level1,
            liquid = true,
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = HvSpace.s24)) {
                val rainIndex = rainSoonIndex(weather.hourly)
                if (rainIndex != null) {
                    val rain = if (rainIndex == 0) stringResource(R.string.weather_now) else stringResource(R.string.weather_in_hours, rainIndex)
                    UprightFact(Glyph.Rain, rain, stringResource(R.string.weather_rain))
                } else {
                    UprightFact(Glyph.Sunset, sunsetText(weather.sunset, formats.minute), stringResource(R.string.weather_sunset))
                }
                UprightFact(Glyph.Wind, stringResource(R.string.weather_wind_speed, weather.windKph), stringResource(R.string.weather_wind))
                UprightFact(Glyph.Droplet, "${weather.humidity}%", stringResource(R.string.weather_humidity))
                UprightFact(Glyph.Aqi, weather.aqi?.toString() ?: "--", stringResource(R.string.weather_air_quality))
            }
        }
    }
}

/** One day in the upright list. The chosen day (its hours are shown above) sits on a soft highlight. */
@Composable
private fun UprightDayRow(
    name: String,
    day: DayForecast,
    low: Int,
    high: Int,
    lowest: Int,
    highest: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val roles = LocalRoles.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(UprightDayRowHeight)
            .background(if (selected) roles.fillStrong else Color.Transparent, RoundedCornerShape(HvRadius.inner))
            .pressScale(onClick = onClick, haptic = Haptic.Tick)
            .padding(horizontal = HvSpace.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = HvType.headline, maxLines = 1, modifier = Modifier.width(UprightDayNameWidth))
        WeatherIcon(day.condition, Modifier.size(DayIconSize))
        Spacer(Modifier.width(HvSpace.s16))
        Text("$low°", style = HvType.headline.copy(color = Dimmer), modifier = Modifier.width(UprightTempWidth))
        // The day's range on the week's scale: where it starts and ends between the week's lowest and highest.
        val track = roles.fillStrong
        val fill = roles.inkPrimary
        Canvas(Modifier.weight(1f).height(UprightRangeHeight)) {
            val span = (highest - lowest).coerceAtLeast(1).toFloat()
            val r = size.height / 2f
            drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            val from = size.width * (low - lowest) / span
            val to = size.width * (high - lowest) / span
            drawRoundRect(
                fill,
                topLeft = Offset(from, 0f),
                size = androidx.compose.ui.geometry.Size((to - from).coerceAtLeast(size.height), size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
            )
        }
        Text(
            "$high°",
            style = HvType.headline,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.width(UprightTempWidth),
        )
    }
}

/** One of the four facts: a glyph, the value, its name. */
@Composable
private fun RowScope.UprightFact(glyph: Glyph, value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphIcon(glyph, size = StatGlyphSize, tint = LocalRoles.current.inkPrimary)
        Spacer(Modifier.height(HvSpace.s8))
        Text(value, style = HvType.headline, maxLines = 1)
        Text(label, style = HvType.caption.copy(color = Dim), maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Left: now

/** "Use my location", shown under the town name until approximate location is allowed (D19). */
@Composable
private fun UseLocationButton(modifier: Modifier = Modifier) {
    if (LocalAppData.current.weather.locationAllowed) return
    val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    com.diy.homeview.ui.kit.PillButton(
        stringResource(R.string.weather_use_location),
        onClick = { ask.ask(com.diy.homeview.ui.kit.PermissionKind.Location) },
        modifier = modifier,
    )
}

@Composable
private fun NowColumn(weather: WeatherSnapshot, time: String, settings: AppSettings, modifier: Modifier) {
    val roles = LocalRoles.current
    val formats = rememberTimeFormats()
    Column(modifier) {
        Text(
            weather.city,
            style = HvType.title1.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        // Sideways there is no room for a pill under the name (the facts at the bottom would be cut), so the ask is a
        // small link on the time's line.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(time, style = HvType.body.copy(color = Dim))
            if (!LocalAppData.current.weather.locationAllowed) {
                val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
                Spacer(Modifier.width(HvSpace.s16))
                Row(
                    Modifier.pressScale({ ask.ask(com.diy.homeview.ui.kit.PermissionKind.Location) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(Glyph.Location, size = 16.dp, tint = roles.inkPrimary)
                    Spacer(Modifier.width(HvSpace.s8))
                    Text(stringResource(R.string.weather_use_location), style = HvType.body.copy(color = roles.inkPrimary, fontWeight = FontWeight.SemiBold))
                }
            }
        }
        Text(
            "${settings.temp(weather.tempC)}°",
            style = HeroTempStyle.copy(color = roles.inkPrimary),
            modifier = Modifier.padding(top = HvSpace.s16).offset(x = -HeroOpticalNudge),
        )
        Spacer(Modifier.height(HvSpace.s16))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherIcon(weather.condition, Modifier.size(WeatherIconSize), weather.isDay)
            Spacer(Modifier.width(HvSpace.s12))
            Column {
                Text(conditionLabel(weather.condition), style = HvType.headline)
                Text(
                    stringResource(R.string.weather_high_low, settings.temp(weather.highC), settings.temp(weather.lowC)),
                    style = HvType.body.copy(color = Dim),
                )
            }
        }
        Spacer(Modifier.weight(1f))

        val rainIndex = rainSoonIndex(weather.hourly)
        Column(verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
            Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
                if (rainIndex != null) {
                    val rain = if (rainIndex == 0) stringResource(R.string.weather_now) else stringResource(R.string.weather_in_hours, rainIndex)
                    StatTile(Glyph.Rain, rain, stringResource(R.string.weather_rain))
                } else {
                    StatTile(Glyph.Sunset, sunsetText(weather.sunset, formats.minute), stringResource(R.string.weather_sunset))
                }
                StatTile(Glyph.Wind, stringResource(R.string.weather_wind_speed, weather.windKph), stringResource(R.string.weather_wind))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
                StatTile(Glyph.Droplet, "${weather.humidity}%", stringResource(R.string.weather_humidity))
                StatTile(Glyph.Aqi, weather.aqi?.toString() ?: "--", stringResource(R.string.weather_air_quality))
            }
        }
    }
}

@Composable
private fun RowScope.StatTile(glyph: Glyph, value: String, label: String) {
    GlassTile(
        Modifier.weight(1f).height(StatTileHeight),
        shape = RoundedCornerShape(HvRadius.card),
        level = HvElevation.level1,
        liquid = true,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = HvSpace.s24), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(glyph, size = StatGlyphSize, tint = LocalRoles.current.inkPrimary)
            Spacer(Modifier.width(HvSpace.s16))
            Column {
                Text(value, style = HvType.headline, maxLines = 1)
                Text(label, style = HvType.caption.copy(color = Dim), maxLines = 1)
            }
        }
    }
}

/** How many hours until rain (0 = now) when one of the coming hours has rain, otherwise null. */
private fun rainSoonIndex(hours: List<HourForecast>): Int? =
    hours.indexOfFirst { it.condition == WeatherCondition.Rain || it.rainChance >= 50 }.takeIf { it >= 0 }

/** The condition's name in the phone's language (the data's own label is English). */
@Composable
internal fun conditionLabel(condition: WeatherCondition): String = stringResource(
    when (condition) {
        WeatherCondition.Sunny -> R.string.weather_condition_sunny
        WeatherCondition.PartlyCloudy -> R.string.weather_condition_partly_cloudy
        WeatherCondition.Cloudy -> R.string.weather_condition_cloudy
        WeatherCondition.Rain -> R.string.weather_condition_rain
    },
)

/**
 * An hourly forecast's time for widgets: "Now" for the current hour, otherwise the hour in the phone's 12/24-hour
 * style (the data's own label is English and 12-hour). Used by the face card and the home-screen widget.
 */
@Composable
internal fun rememberHourLabel(): (com.diy.homeview.data.weather.HourForecast) -> String {
    val formats = rememberTimeFormats()
    val now = stringResource(R.string.weather_now)
    return remember(formats, now) {
        { h -> if (h.isNow) now else if (h.hour in 0..23) LocalTime.of(h.hour, 0).format(formats.hour) else h.label }
    }
}

/** Hour and minute formats that follow the phone's 12/24-hour setting. 12-hour keeps the data's own "6 AM" look. */
private class TimeFormats(val hour: DateTimeFormatter, val minute: DateTimeFormatter)

@Composable
private fun rememberTimeFormats(): TimeFormats {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    val locale = Locale.getDefault()
    return remember(is24, locale) {
        if (is24) {
            val clock = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "Hm"), locale)
            TimeFormats(clock, clock)
        } else {
            TimeFormats(DateTimeFormatter.ofPattern("h a", locale), DateTimeFormatter.ofPattern("h:mm a", locale))
        }
    }
}

/** The data layer writes the sunset as "6:05 PM"; show it in the phone's style, or as given if it can't be read. */
private fun sunsetText(raw: String, minute: DateTimeFormatter): String =
    runCatching { LocalTime.parse(raw, DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())).format(minute) }.getOrDefault(raw)

/**
 * The hour of day of the first entry of a day's hours. The data has labels only, so this follows its contract
 * (Weather.kt, DayForecast): today runs from the current hour to 11 PM, other days from midnight. The hours are
 * consecutive, so entry i is hour (first + i) % 24, also where today runs on into tomorrow.
 */
private fun firstHourOf(day: DayForecast, isToday: Boolean): Int =
    if (isToday && day.hours.isNotEmpty()) (24 - day.hours.size).coerceIn(0, 23) else 0

/** A column's time: "Now" for the current hour, otherwise the hour in the phone's 12/24-hour style. */
private fun hourLabel(first: Int, i: Int, startsNow: Boolean, now: String, format: DateTimeFormatter): String =
    if (startsNow && i == 0) now else LocalTime.of((first + i) % 24, 0).format(format)

// ---------------------------------------------------------------------------------------------------------------
// Right: forecast panel

@Composable
private fun ForecastPanel(days: List<DayForecast>, index: Int, settings: AppSettings, onPick: (Int) -> Unit, modifier: Modifier) {
    val day = days[index]
    val lite = !LocalAppSettings.current.blurEnabled
    val formats = rememberTimeFormats()
    GlassTile(modifier, shape = RoundedCornerShape(HvRadius.tile), level = HvElevation.level3, liquid = true) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s32)) {
            Text(stringResource(R.string.weather_forecast).uppercase(), style = HvType.eyebrow.copy(color = LocalRoles.current.inkSecondary))
            AnimatedContent(
                targetState = index,
                transitionSpec = { fadeIn(HvMotion.effect(lite)) togetherWith fadeOut(HvMotion.effect(lite)) },
                label = "dayTitle",
            ) { i ->
                val d = days[i]
                Column {
                    Text(dayTitle(d, i), style = HvType.title2)
                    Spacer(Modifier.height(HvSpace.s4))
                    Text(summary(d, isToday = i == 0, settings, formats.hour), style = HvType.body.copy(color = Dim), maxLines = 2)
                }
            }
            Spacer(Modifier.height(HvSpace.s24))
            DayStrip(days, index, settings, onPick)
            Spacer(Modifier.height(HvSpace.s24))
            // Late in the evening today has only a few hours left, so it runs on into tomorrow's first hours.
            val hours = if (index == 0 && day.hours.size < 12 && days.size > 1) {
                day.hours + days[1].hours.take(12 - day.hours.size)
            } else {
                day.hours
            }
            val isToday = index == 0
            key(index) {
                HourlyChart(
                    hours,
                    firstHour = firstHourOf(day, isToday),
                    startsNow = isToday && day.hours.isNotEmpty(),
                    hourFormat = formats.hour,
                    settings = settings,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun dayTitle(day: DayForecast, i: Int): String = when {
    i == 0 -> stringResource(R.string.weather_today)
    i == 1 -> stringResource(R.string.weather_tomorrow)
    day.date != null -> day.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
    else -> day.label
}

/** One line about the day, like "Rain likely from 3 PM (75%). High 33°, low 26°." */
@Composable
private fun summary(day: DayForecast, isToday: Boolean, settings: AppSettings, hourFormat: DateTimeFormatter): String {
    val wet = day.hours.indexOfFirst { it.rainChance >= 50 || it.condition == WeatherCondition.Rain }
    val startsNow = isToday && day.hours.isNotEmpty()
    val lead = when {
        wet == 0 && startsNow -> stringResource(R.string.weather_summary_rain_now, day.rainChance)
        wet >= 0 -> {
            val from = hourLabel(firstHourOf(day, isToday), wet, startsNow, stringResource(R.string.weather_now), hourFormat)
            stringResource(R.string.weather_summary_rain_from, from, day.rainChance)
        }
        day.rainChance >= 30 -> stringResource(R.string.weather_summary_showers, day.rainChance)
        else -> stringResource(R.string.weather_summary_dry, conditionLabel(day.condition))
    }
    val wind = day.hours.maxOfOrNull { it.windKph }
    val high = settings.temp(day.highC)
    val low = settings.temp(day.lowC)
    return if (wind != null) {
        stringResource(R.string.weather_summary_temps_wind, lead, high, low, wind)
    } else {
        stringResource(R.string.weather_summary_temps, lead, high, low)
    }
}

/** The coming days as one strip with a soft glass thumb that slides to the chosen day. */
@Composable
private fun DayStrip(days: List<DayForecast>, index: Int, settings: AppSettings, onPick: (Int) -> Unit) {
    val lite = !LocalAppSettings.current.blurEnabled
    val roles = LocalRoles.current
    val today = stringResource(R.string.weather_today)
    BoxWithConstraints(Modifier.fillMaxWidth().height(StripHeight)) {
        val segment = maxWidth / days.size
        val x by animateDpAsState(segment * index, HvMotion.toggle(lite), label = "dayThumb")
        val thumb = RoundedCornerShape(HvRadius.inner)
        Box(
            Modifier
                .offset(x = x)
                .width(segment)
                .fillMaxHeight()
                .background(roles.fillStrong, thumb)
                .border(ThumbRimWidth, Brush.verticalGradient(listOf(roles.inkSecondary, roles.hairline)), thumb),
        )
        Row(Modifier.fillMaxSize()) {
            days.forEachIndexed { i, d ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().pressScale(onClick = { onPick(i) }, haptic = Haptic.Tick),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // The first day is today (the data's own label for it is English).
                    Text((if (i == 0) today else d.label).uppercase(), style = HvType.eyebrowCompact.copy(color = if (i == index) roles.inkPrimary else Dim))
                    Spacer(Modifier.height(HvSpace.s8))
                    WeatherIcon(d.condition, Modifier.size(DayIconSize))
                    Spacer(Modifier.height(HvSpace.s8))
                    Text("${settings.temp(d.highC)}°", style = HvType.label)
                    Text("${settings.temp(d.lowC)}°", style = HvType.caption.copy(color = Dimmer))
                }
            }
        }
    }
}

private val StripHeight = 152.dp

/**
 * The chosen day hour by hour, scrolling sideways: time, icon, a smooth temperature curve with the value over each
 * point, and the chance of rain (shown from 20%). The current hour sits on a soft highlight.
 */
@Composable
private fun HourlyChart(
    hours: List<HourForecast>,
    /** The hour of day of hours[0]; see firstHourOf. */
    firstHour: Int,
    /** hours[0] is the current hour, shown as "Now" on a highlight. */
    startsNow: Boolean,
    hourFormat: DateTimeFormatter,
    settings: AppSettings,
    modifier: Modifier,
) {
    if (hours.isEmpty()) {
        Box(modifier) { Text(stringResource(R.string.weather_no_hourly), style = HvType.body.copy(color = Dim)) }
        return
    }
    val roles = LocalRoles.current
    val ink = roles.inkPrimary
    val curveFill = roles.fillStrong
    val measurer = rememberTextMeasurer()
    val tempStyle = HvType.label.copy(color = ink)
    val temps = hours.map { settings.temp(it.tempC) }
    // Measured once per set of temperatures, not on every draw.
    val tempLabels = remember(temps, tempStyle, measurer) { temps.map { measurer.measure("$it°", tempStyle) } }
    val now = stringResource(R.string.weather_now)
    val labels = remember(firstHour, startsNow, hours.size, now, hourFormat) {
        List(hours.size) { i -> hourLabel(firstHour, i, startsNow, now, hourFormat) }
    }
    // At least 6 degrees of height, centred, so a flat evening doesn't sit on the floor of the chart.
    val mid = (temps.min() + temps.max()) / 2f
    val half = maxOf((temps.max() - temps.min()) / 2f, 3f)
    val lo = mid - half
    val hi = mid + half

    BoxWithConstraints(modifier.fadeEdges()) {
        // At least eight hours across the panel; more scroll.
        val colWidth = maxOf(HourMinWidth, maxWidth / ceil(minOf(hours.size, 8).toFloat()).coerceAtLeast(1f))
        // A coming day (starting at midnight) opens at 6 AM (scroll back for the night hours); today opens at now.
        val startCol = if (!startsNow && firstHour == 0) MorningHour.coerceAtMost(hours.lastIndex) else 0
        val startPx = with(LocalDensity.current) { (colWidth * startCol).roundToPx() }
        Box(Modifier.horizontalScroll(rememberScrollState(startPx))) {
            Box(Modifier.width(colWidth * hours.size).fillMaxHeight()) {
                // The curve, under the columns.
                Canvas(Modifier.fillMaxSize()) {
                    val cw = colWidth.toPx()
                    val top = CurveTop.toPx() + CurveLabelRoom.toPx()
                    val bottom = size.height - CurveBottomGap.toPx()
                    val pts = temps.mapIndexed { i, t ->
                        val f = (t - lo) / (hi - lo)
                        Offset(cw * (i + 0.5f), bottom - f * (bottom - top))
                    }
                    val line = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 1 until pts.size) {
                            val a = pts[i - 1]
                            val b = pts[i]
                            val mid = (a.x + b.x) / 2f
                            cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                        }
                    }
                    val fill = Path().apply {
                        addPath(line)
                        lineTo(pts.last().x, size.height)
                        lineTo(pts.first().x, size.height)
                        close()
                    }
                    drawPath(fill, Brush.verticalGradient(listOf(curveFill, Color.Transparent), startY = top, endY = size.height))
                    drawPath(line, ink.copy(alpha = 0.9f), style = Stroke(width = CurveStroke.toPx(), cap = StrokeCap.Round))
                    pts.forEachIndexed { i, p ->
                        drawCircle(ink, PointRadius.toPx(), p)
                        val label = tempLabels[i]
                        drawText(label, topLeft = Offset(p.x - label.size.width / 2f, p.y - label.size.height - LabelLift.toPx()))
                    }
                }
                Row(Modifier.fillMaxSize()) {
                    hours.forEachIndexed { i, h ->
                        HourColumn(h, labels[i], now = startsNow && i == 0, Modifier.width(colWidth).fillMaxHeight())
                    }
                }
            }
        }
    }
}

private val HourMinWidth = 84.dp
private val CurveTop = 104.dp
private val CurveBottomGap = 52.dp

/** Space kept above the highest point for its value. */
private val CurveLabelRoom = 30.dp
private val CurveStroke = 3.dp
private val PointRadius = 5.dp

/** Gap between a point and the value above it. */
private val LabelLift = 10.dp

/** The hour a coming day opens at (its hours start at midnight). */
private const val MorningHour = 6

@Composable
private fun HourColumn(hour: HourForecast, label: String, now: Boolean, modifier: Modifier) {
    val roles = LocalRoles.current
    Column(
        modifier
            .padding(horizontal = HvSpace.s4)
            .then(if (now) Modifier.background(roles.fillSubtle, RoundedCornerShape(HvRadius.inner)) else Modifier)
            .padding(vertical = HvSpace.s12),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = HvType.caption.copy(color = if (now) roles.inkPrimary else Dim, fontWeight = if (now) FontWeight.Bold else FontWeight.Medium),
        )
        Spacer(Modifier.height(HvSpace.s12))
        WeatherIcon(hour.condition, Modifier.size(WeatherIconSize), hour.isDay)
        Spacer(Modifier.weight(1f))
        Text(
            if (hour.rainChance >= 20) "${hour.rainChance}%" else "",
            style = HvType.caption.copy(color = RainBlue, fontWeight = FontWeight.SemiBold),
        )
    }
}

/** Fades the left and right 32 dp, so hours that scroll out of the panel go softly. */
private fun Modifier.fadeEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = HvSpace.s32.toPx() / size.width
        drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

@Preview(widthDp = 1280, heightDp = 800, name = "Weather")
@Composable
private fun WeatherPreview() {
    HomeViewTheme { DesignCanvas { WeatherScreen() } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Weather S23")
@Composable
private fun WeatherS23Preview() {
    HomeViewTheme { DesignCanvas { WeatherScreen() } }
}
