package com.diy.homeview.screens.homescreen

import com.diy.homeview.data.calendar.upNextRows
import androidx.compose.foundation.layout.aspectRatio
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.TileHeaderHeight
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.rememberUserScene
import com.diy.homeview.ui.canvas.LocalCanvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.edition.Edition
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.media.ArtworkColors
import com.diy.homeview.data.weather.WeatherCondition
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.screens.faces.FaceId
import com.diy.homeview.screens.faces.faceBackdropColor
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.kit.BigNumber
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.Glass
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphButton
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.WeatherIcon
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.kit.rememberTimeText
import com.diy.homeview.ui.kit.rememberMinuteMillis
import com.diy.homeview.ui.kit.rememberToday
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvType
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The apps on the home screen. */
enum class HomeAppId(@StringRes val label: Int) {
    NowPlaying(R.string.home_now_playing),
    Calendar(R.string.home_app_calendar),
    Weather(R.string.home_app_weather),
    Timer(R.string.home_app_timer),
    Rides(R.string.home_app_ride_home),
    Settings(R.string.home_app_settings),
}

/**
 * Art, not UI colours: the dock's app-icon pictures, the profile picture and the empty-artwork placeholder. They are
 * drawings and look the same on every scene.
 */
private object HomeArt {
    val nowPlayingIcon = listOf(Color(0xFFFF6B8B), Color(0xFFFF2D55))
    val calendarPaper = Color.White
    val calendarWeekday = HvColors.todayRed
    val calendarDay = Color(0xFF1C1C1E)
    val weatherIcon = listOf(Color(0xFF3A8DEB), Color(0xFF8CC8F5))
    val timerIcon = listOf(Color(0xFF4A6BDB), Color(0xFF223C94))
    val ridesIcon = listOf(HvColors.cheaperGreen, Color(0xFF1E9E48))
    val settingsIcon = listOf(Color(0xFF8A93A3), Color(0xFF4A5260))
    /** Glyphs and strokes on the coloured icons. */
    val iconGlyph = Color.White
    val profile = listOf(Color(0xFFA0A4AE), Color(0xFF4A4E59))
    /** Empty artwork: the same placeholder as the Home face's Now Playing tile. */
    val emptyTop = Color(0x26FFFFFF)
    val emptyBottom = Color(0x14FFFFFF)
    val emptyGlyph = Color.White.copy(alpha = 0.55f)
}

/** The empty-artwork placeholder fill (the Home face's Now Playing tile draws the same). */
private fun emptyArtBrush() = Brush.verticalGradient(listOf(HomeArt.emptyTop, HomeArt.emptyBottom))

// Layout on the 1280 x 800 canvas (all multiples of 8):
//   header      y 40..170   date over the time at the left margin, profile picture at the right margin
//   widgets     y 208..584  one row of three equal glass widgets, 24 dp apart
//   dock        y 640..752  the five apps in a glass pill; 56 dp of air above it, 48 dp below (the home pill sits under it)
private val SideMargin = HvDimens.contentMargin
private val TopMargin = HvLayout.headerTop
private val WidgetTop = 208.dp
private val WidgetHeight = 376.dp
private val WidgetGap = HvSpace.s24
private val DockIcon = 88.dp
private val DockPadding = HvSpace.s24 // same inner padding as the widgets
private val DockHeight = DockIcon + DockPadding * 2
private val DockBottom = HvSpace.s48
/** Upright only: the air between the widgets and the dock, and the tallest a widget gets. */
private val DockAir = 56.dp
private val UprightWidgetMax = 480.dp

/**
 * One row of equal widgets between the side margins: three on the tablet (about 379 wide), four on a wide phone
 * screen (about 368 wide, the fourth is Ride Home).
 */
private class WidgetRow(canvas: com.diy.homeview.ui.canvas.CanvasInfo, val side: Dp, val count: Int) {
    private val upright = canvas.isPortrait
    val top: Dp = canvas.top(TopMargin)
    private val widgetTop = top - TopMargin + WidgetTop
    val width: Dp = if (upright) (canvas.width - side * 2 - WidgetGap) / 2 else (canvas.width - side * 2 - WidgetGap * (count - 1)) / count

    /** Upright: two columns, as tall as the room above the dock allows (at most [UprightWidgetMax]). */
    private val uprightHeight: Dp = minOf(
        UprightWidgetMax,
        (canvas.height - DockBottom - DockHeight - DockAir - widgetTop - WidgetGap) / 2,
    )

    fun cell(index: Int): Modifier = if (upright) {
        val column = index % 2
        val row = index / 2
        // An odd last widget (three widgets) takes the whole row.
        val full = index == count - 1 && count % 2 == 1
        Modifier
            .offset(side + (width + WidgetGap) * column, widgetTop + (uprightHeight + WidgetGap) * row)
            .size(if (full) width * 2 + WidgetGap else width, uprightHeight)
    } else {
        Modifier
            .offset(side + (width + WidgetGap) * index, widgetTop)
            .size(width, WidgetHeight)
    }
}

/**
 * Home screen: a calm layout on a soft gradient taken from the face you were on. Top left: today's date over the
 * time. Top right: the profile picture. Then three widgets (weather, now playing, up next) and a glass dock with
 * the five apps. Swipe up from the bottom edge goes back to the face.
 */
@Composable
fun HomeScreen(onOpenApp: (HomeAppId) -> Unit, modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    val weather by LocalAppData.current.weather.weather.collectAsState()
    val today by rememberToday()
    val time by rememberTimeText()

    val faces = FaceId.entries
    val face = faces[settings.faceIndex.coerceIn(0, faces.lastIndex)]
    val base = faceBackdropColor(face, settings.variantOf(face.ordinal))

    val user = rememberUserScene(base, Appearance.Dark, ambientKey = "home-$base") { drift -> Atmosphere(base, Appearance.Dark, drift = drift) }
    ProvideScene(user.scene) {
    GlassBackdropHost(
        background = user.background,
        sceneKey = user.key,
        // Swallow touches that miss everything, so nothing underneath is tapped by accident.
        modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
    ) {
        val canvas = LocalCanvas.current
        // Private mode hides Ride Home (D16): the other widgets then share its room instead of leaving a gap.
        val locked = com.diy.homeview.ui.display.LocalPrivacy.current.locked
        val row = remember(canvas, locked) {
            WidgetRow(canvas, canvas.side(SideMargin), if ((canvas.isWide || canvas.isPortrait) && Edition.HasRides && !locked) 4 else 3)
        }

        // Header
        Column(Modifier.padding(start = row.side, top = row.top)) {
            Text(
                today.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())).uppercase(),
                style = HvType.eyebrow.copy(color = LocalRoles.current.inkSecondary),
            )
            Text(time, style = HvType.clockStyle(HvType.numeralS).copy(fontWeight = FontWeight.SemiBold))
        }
        ProfileCircle(Modifier.align(Alignment.TopEnd).padding(end = row.side, top = row.top - TopMargin + HvSpace.s64 + HvSpace.s8))

        // Widgets
        WeatherWidget(
            city = weather.city,
            temp = settings.temp(weather.tempC),
            high = settings.temp(weather.highC),
            low = settings.temp(weather.lowC),
            condition = weather.condition,
            isDay = weather.isDay,
            onClick = { onOpenApp(HomeAppId.Weather) },
            modifier = row.cell(0).staggerIn(0),
        )
        NowPlayingWidget(onClick = { onOpenApp(HomeAppId.NowPlaying) }, modifier = row.cell(1).staggerIn(1))
        UpNextWidget(onClick = { onOpenApp(HomeAppId.Calendar) }, modifier = row.cell(2).staggerIn(2))
        // Ride Home's fares hint at where home is: hidden in private mode.
        if (row.count > 3) {
            Edition.RideHomeWidget(onClick = { onOpenApp(HomeAppId.Rides) }, modifier = row.cell(3).staggerIn(3))
        }

        // The five apps in one glass pill, centred.
        GlassTile(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = DockBottom)
                .height(DockHeight),
            shape = RoundedCornerShape(HvRadius.tile), // same corner as the widgets
            liquid = true,
            // The dock is a control, not content: Prominent glass (brighter rim, a shadow) so it reads as something to press.
            variant = Glass.Prominent,
        ) {
            Row(
                Modifier.fillMaxHeight().padding(horizontal = HvSpace.s24),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HvSpace.s24),
            ) {
                // Ride Home is in the dock only in the personal build.
                HomeAppId.entries.filter { it != HomeAppId.Rides || Edition.HasRides }.forEachIndexed { i, app ->
                    Box(Modifier.staggerIn(3 + i)) {
                        AppIcon(app, today.dayOfMonth, today.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())) {
                            onOpenApp(app)
                        }
                    }
                }
            }
        }
    }
    }
}

private val HeaderHeight = TileHeaderHeight

@Composable
private fun WeatherWidget(
    city: String,
    temp: Int,
    high: Int,
    low: Int,
    condition: WeatherCondition,
    isDay: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    GlassTile(modifier, onClick = onClick, liquid = true) {
        Column(
            Modifier.fillMaxSize().padding(HvSpace.s24),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TileHeader(
                    if (isDay) Glyph.Sun else Glyph.Moon,
                    city,
                    Modifier.weight(1f),
                    trailing = { GlyphIcon(Glyph.Location, size = 16.dp, tint = LocalRoles.current.inkSecondary) },
                )
                WeatherIcon(condition, Modifier.size(HeaderHeight), isDay)
            }
            BigNumber("$temp°", style = HvType.numeralM, weight = FontWeight.Medium)
            Column {
                Text(com.diy.homeview.screens.weather.conditionLabel(condition), style = HvType.headline)
                Text(stringResource(R.string.home_weather_high_low, high, low), style = HvType.label.copy(fontWeight = FontWeight.Normal, color = LocalRoles.current.inkSecondary))
            }
        }
    }
}

/** Album art, title, artist and a play / pause button. Tapping the widget opens Now Playing. */
@Composable
private fun NowPlayingWidget(onClick: () -> Unit, modifier: Modifier) {
    val repo = LocalAppData.current.nowPlaying
    val state by repo.nowPlaying.collectAsState()
    val colors = state?.colors ?: ArtworkColors.Fallback
    val playing = state?.isPlaying == true
    GlassTile(modifier, onClick = onClick, liquid = true) {
        Column(
            Modifier.fillMaxSize().padding(HvSpace.s24),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TileHeader(Glyph.Note, stringResource(R.string.home_now_playing), Modifier.weight(1f))
                GlyphButton(
                    if (playing) Glyph.Pause else Glyph.Play,
                    stringResource(if (playing) R.string.home_pause else R.string.home_play),
                    { repo.togglePlayPause() },
                    size = HeaderHeight,
                    tint = LocalRoles.current.inkPrimary,
                )
            }
            // The artwork takes all the room between the header and the words (a square), so the card is never half empty.
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = HvSpace.s16), contentAlignment = Alignment.CenterStart) {
                // A fixed slot, so nothing moves when the artwork arrives.
                val shape = RoundedCornerShape(HvRadius.inner)
                Box(
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                        .clip(shape)
                        .background(
                            if (state == null) emptyArtBrush()
                            else Brush.verticalGradient(listOf(colors.dominant, colors.dark)),
                        )
                        .then(if (state == null) Modifier.border(1.dp, LocalRoles.current.hairline, shape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val art = state?.artwork
                    if (art != null) {
                        Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else if (state == null) {
                        GlyphIcon(Glyph.Note, size = 56.dp, tint = HomeArt.emptyGlyph)
                    }
                }
            }
            Column {
                Text(
                    state?.title ?: stringResource(R.string.home_nothing_playing),
                    style = HvType.headline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state?.artist ?: stringResource(R.string.home_tap_to_open),
                    style = HvType.label.copy(fontWeight = FontWeight.Normal, color = LocalRoles.current.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}


/** The leading slot of a widget-list row (a vehicle glyph, an event's colour bar). */
private val RowLeadWidth = 40.dp

/** An event's colour bar in Up Next. */
private val EventBarWidth = 5.dp

/** One row of a widget list: a 40 dp leading slot, a headline over a dimmer line. Up Next and Ride Home share it. */
@Composable
internal fun WidgetRow(leading: @Composable () -> Unit, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = RowLeadWidth, height = HvSpace.s48), contentAlignment = Alignment.CenterStart) { leading() }
        Column(Modifier.padding(start = HvSpace.s16)) {
            Text(title, style = HvType.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = HvType.label.copy(fontWeight = FontWeight.Normal, color = LocalRoles.current.inkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


/** Today's next events from the calendar. Tapping the widget opens Calendar. */
@Composable
private fun UpNextWidget(onClick: () -> Unit, modifier: Modifier) {
    val calendar = LocalAppData.current.calendar
    val today by rememberToday()
    // "Now" is read again each minute (and on a new day or calendar change), so finished events drop off the list.
    val minute = rememberMinuteMillis()
    val rows = remember(today, calendar.revision, minute()) { upNextRows(calendar, today, LocalTime.now()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val timeFormat = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "H:mm" else "h:mm a", Locale.getDefault()) }
    val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    GlassTile(modifier, onClick = { if (calendar.hasAccess) onClick() else ask.ask(com.diy.homeview.ui.kit.PermissionKind.Calendar) }, liquid = true) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s24)) {
            TileHeader(Glyph.Clock, stringResource(R.string.home_up_next), Modifier.fillMaxWidth())
            if (rows.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Text(stringResource(if (calendar.hasAccess) R.string.home_nothing_scheduled else R.string.home_tap_to_allow_calendar), style = HvType.headline.copy(color = LocalRoles.current.inkSecondary))
                }
            } else {
                // Up to three rows spread over the body: what is left today, then tomorrow's.
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
                    for (row in rows) {
                        val event = row.event
                        val private = com.diy.homeview.ui.display.LocalPrivacy.current.locked
                        val whenText = if (event.allDay || event.start == null) stringResource(R.string.home_all_day) else event.start.format(timeFormat)
                        WidgetRow(
                            leading = {
                                Box(Modifier.size(width = EventBarWidth, height = HvSpace.s48).clip(HvRadius.full).background(Color(event.color)))
                            },
                            title = if (private) stringResource(R.string.private_event) else event.title,
                            detail = if (row.tomorrow) stringResource(R.string.home_tomorrow_at, whenText) else whenText,
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun ProfileCircle(modifier: Modifier) {
    Box(
        modifier
            .size(HvSpace.s64)
            .background(Brush.verticalGradient(HomeArt.profile), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("N", style = HvType.title2.copy(fontWeight = FontWeight.SemiBold))
    }
}

/** An app icon in the dock. The pictures are our own drawings. */
@Composable
private fun AppIcon(app: HomeAppId, day: Int, weekday: String, onClick: () -> Unit) {
    val label = stringResource(app.label)
    Box(
        Modifier
            .semantics { contentDescription = label }
            .pressScale(onClick = onClick)
            .size(DockIcon)
            .clip(RoundedCornerShape(HvRadius.inner)),
        contentAlignment = Alignment.Center,
    ) {
        when (app) {
            HomeAppId.NowPlaying -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(HomeArt.nowPlayingIcon)))
                GlyphIcon(Glyph.Note, size = 52.dp, tint = HomeArt.iconGlyph)
            }
            HomeAppId.Calendar -> {
                Box(Modifier.fillMaxSize().background(HomeArt.calendarPaper))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(weekday.uppercase(), style = HvType.micro.copy(fontWeight = FontWeight(600), color = HomeArt.calendarWeekday))
                    Text(day.toString(), style = HvType.title1.copy(fontWeight = FontWeight.Light, color = HomeArt.calendarDay))
                }
            }
            HomeAppId.Weather -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(HomeArt.weatherIcon)))
                WeatherIcon(WeatherCondition.PartlyCloudy, Modifier.size(62.dp))
            }
            HomeAppId.Timer -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(HomeArt.timerIcon)))
                Canvas(Modifier.size(60.dp)) {
                    // Two nested 12-sided shapes, like the timer wheel: a glassy outer ring and a solid centre.
                    fun ngon(r: Float): androidx.compose.ui.graphics.Path = androidx.compose.ui.graphics.Path().apply {
                        for (j in 0 until 12) {
                            val a = Math.toRadians((j + 0.5) * 30.0)
                            val x = size.width / 2 + r * kotlin.math.cos(a).toFloat()
                            val y = size.height / 2 + r * kotlin.math.sin(a).toFloat()
                            if (j == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(ngon(size.width / 2), HomeArt.iconGlyph.copy(alpha = 0.22f))
                    drawPath(ngon(size.width / 2), HomeArt.iconGlyph, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
                    drawPath(ngon(size.width * 0.26f), HomeArt.iconGlyph)
                }
            }
            HomeAppId.Rides -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(HomeArt.ridesIcon)))
                GlyphIcon(Glyph.Car, size = 58.dp, tint = HomeArt.iconGlyph)
            }
            HomeAppId.Settings -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(HomeArt.settingsIcon)))
                GlyphIcon(Glyph.Settings, size = 58.dp, tint = HomeArt.iconGlyph)
            }
        }
    }
}

@Preview(widthDp = 1280, heightDp = 800, name = "Home screen")
@Composable
private fun HomeScreenPreview() {
    HomeViewTheme { DesignCanvas { HomeScreen(onOpenApp = {}) } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Home screen S23")
@Composable
private fun HomeScreenS23Preview() {
    HomeViewTheme { DesignCanvas { HomeScreen(onOpenApp = {}) } }
}
