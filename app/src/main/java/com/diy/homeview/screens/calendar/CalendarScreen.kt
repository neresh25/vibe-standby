package com.diy.homeview.screens.calendar

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.kit.Tag
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.kit.AtmospherePool
import com.diy.homeview.ui.kit.AtmosphereLook
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.ProvideScene
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.calendar.CalendarEvent
import com.diy.homeview.data.calendar.CalendarRepository
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphButton
import com.diy.homeview.ui.kit.hvShadow
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.kit.rememberTimeText
import com.diy.homeview.ui.kit.rememberToday
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import com.diy.homeview.ui.kit.Haptic

// ---------------------------------------------------------------------------------------------------------------
// Scene art (DESIGN.md §2: per-screen palettes are scene definitions, not UI colours): a deep indigo wash with the
// same coral, sky, lilac and warm pools. Dark like every other screen (Neresh, 2026-11-24: the light page was "a flash
// bang" when opened from the dark home screen).

/** The scene's seed: the lilac the glass is tinted with. */
private val CalendarSeed = Color(0xFFB8B4D8)

/** A deep indigo wash with soft colour pools (coral, sky, lilac, a little warmth), so the glass panels have something to bend. */
private val CalendarLook = AtmosphereLook(
    wash = listOf(Color(0xFF2A2338), Color(0xFF1C1C2E), Color(0xFF131826)),
    pools = listOf(
        AtmospherePool(Color(0x8CB0504A), 0.10f, 0.05f, 0.75f, ofWidth = false), // coral, behind the month
        AtmospherePool(Color(0x804A6FB8), 0.62f, 1.00f, 0.85f, ofWidth = false), // sky, under the events
        AtmospherePool(Color(0x737A5CB8), 0.95f, 0.15f, 0.70f, ofWidth = false), // lilac, top right
        AtmospherePool(Color(0x4DB08A3A), 0.36f, 0.95f, 0.55f, ofWidth = false), // a little warmth at the bottom
    ),
    diagonal = true,
)

// A dark scene: white ink from the dark colour roles, red for today and the time.
private val Ink = HvRoles.Dark.inkPrimary
private val MutedInk = HvRoles.Dark.inkSecondary
private val FaintInk = HvRoles.Dark.inkTertiary
private val Hairline = HvRoles.Dark.hairline
private val FillSubtle = HvRoles.Dark.fillSubtle
/** The raised white disc and thumb of the selected day. */
private val SelectedFill = HvRoles.Dark.selected
/** Ink on the white selected disc and thumb (dark), and the dark red for today on it (the bright red fails on white). */
private val OnSelected = HvRoles.Dark.onSelected
private val RedOnSelected = HvRoles.Light.accentInk(Accent.Red)
// Red used for TEXT (weekday, "Today"): the dark roles' lighter red, readable on the dark glass.
private val RedInk = HvRoles.Dark.accentInk(Accent.Red)
/** Today's filled disc, and the ink on it. */
private val RedFill = HvRoles.Dark.accentFill(Accent.Red)
private val OnRed = HvRoles.Dark.onAccent(Accent.Red)

/**
 * Date and time formats for the reader's locale and 12/24-hour setting. Built in composition (keyed on both), never
 * cached in a top-level val, so a change of language or clock setting is picked up.
 */
private class CalendarFormats(val locale: Locale, is24Hour: Boolean) {
    val time: DateTimeFormatter = DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm", locale)

    /** The AM/PM marker, or null on a 24-hour clock. */
    val amPm: DateTimeFormatter? = if (is24Hour) null else DateTimeFormatter.ofPattern("a", locale)
    val dayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", locale)
    val weekdayDay: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d", locale)

    /** "9:30 AM", or "09:30" style on a 24-hour clock. */
    fun clock(t: LocalTime): String = time.format(t) + (amPm?.let { " " + it.format(t) } ?: "")
}

private val LocalCalendarFormats = staticCompositionLocalOf { CalendarFormats(Locale.getDefault(), false) }

/**
 * The events of each day, read from the repository once and reused by the month grid, the week, the day and the next
 * day. A new one is made when the repository's revision changes.
 */
private class DayEvents(private val repo: CalendarRepository) {
    private val cache = HashMap<LocalDate, List<CalendarEvent>>()
    operator fun get(date: LocalDate): List<CalendarEvent> = cache.getOrPut(date) { repo.eventsOn(date) }
    val hasAccess: Boolean get() = repo.hasAccess
}

/**
 * Calendar (landscape), sample events, on a light backdrop with soft colour pools that the liquid glass bends.
 *
 * - Left: the month in a glass panel. Today is a filled red circle, the selected day a raised white disc, the
 *   selected day's week a faint band, and each day carries up to three dots in its events' colours.
 * - Middle: the day. A heading (red weekday, big date, event count, the time on the right), then the week as one
 *   glass capsule with a sliding white thumb (a different shape from the month grid on purpose, so the two don't
 *   read as two calendars), then the events as glass cards: times in their own column, a colour capsule, title.
 * - Wide screens: tomorrow in a second glass panel on the right.
 */
@Composable
fun CalendarScreen(modifier: Modifier = Modifier) {
    val repo = LocalAppData.current.calendar
    val days = remember(repo, repo.revision) { DayEvents(repo) }
    val today by rememberToday() // rolls over at midnight
    var selected by remember { mutableStateOf(today) }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val canvas = LocalCanvas.current
    val side = canvas.side(HvDimens.contentMargin)
    val pick: (LocalDate) -> Unit = { selected = it; month = YearMonth.from(it) }
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val formats = remember(locale, is24Hour) { CalendarFormats(locale, is24Hour) }

    CompositionLocalProvider(LocalCalendarFormats provides formats) {
        ProvideScene(Scene(SceneKind.Atmosphere, Appearance.Dark, CalendarSeed)) {
            GlassBackdropHost(background = { Atmosphere(CalendarSeed, Appearance.Dark, look = CalendarLook) }, modifier = modifier) {
                if (canvas.isPortrait) {
                    // Upright: the month on top, the chosen day under it.
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = side)
                            .padding(top = canvas.top(HvDimens.contentMargin), bottom = HvDimens.contentMargin),
                        verticalArrangement = Arrangement.spacedBy(HvSpace.s32),
                    ) {
                        // Upright (Neresh, 2026-11-24): the day and the time on top, then the month; no week capsule,
                        // the month already shows the week.
                        DayHeading(selected, today, days)
                        MonthPanel(
                            month = month,
                            today = today,
                            selected = selected,
                            days = days,
                            onMonth = { month = it },
                            onPick = pick,
                            modifier = Modifier.fillMaxWidth().height(UprightMonthHeight),
                        )
                        DayPane(selected, today, days, onPick = pick, modifier = Modifier.fillMaxWidth().weight(1f), compact = true)
                    }
                } else Row(
                    Modifier.fillMaxSize().padding(horizontal = side, vertical = HvDimens.contentMargin),
                    horizontalArrangement = Arrangement.spacedBy(HvSpace.s32),
                ) {
                    MonthPanel(
                        month = month,
                        today = today,
                        selected = selected,
                        days = days,
                        onMonth = { month = it },
                        onPick = pick,
                        modifier = Modifier.width(MonthPanelWidth).fillMaxHeight(),
                    )
                    DayPane(selected, today, days, onPick = pick, modifier = Modifier.weight(1f).fillMaxHeight())
                    if (canvas.isWide) {
                        NextDayPanel(selected.plusDays(1), today, days, Modifier.width(NextDayWidth).fillMaxHeight())
                    }
                }
            }
        }
    }
}

private val MonthPanelWidth = 456.dp

/** Upright: the month panel's height above the day. */
private val UprightMonthHeight = 640.dp
private val NextDayWidth = 392.dp

// ---------------------------------------------------------------------------------------------------------------
// Month panel

/** The year line's height, which is also the drawn height of the "Today" chip beside it. */
private val ChipHeight = 32.dp
/** The chip's touch area: taller than the chip, without changing the line's height. */
private val ChipTouchHeight = 48.dp
private val MonthButtonSize = 52.dp
/** Space above and below each week row of the grid. */
private val GridRowInset = 2.dp
private val DayDiscSize = 46.dp
private val EventDotSize = 6.dp

@Composable
private fun MonthPanel(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    days: DayEvents,
    onMonth: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lite = !LocalAppSettings.current.blurEnabled
    val locale = LocalCalendarFormats.current.locale
    GlassTile(modifier, shape = RoundedCornerShape(HvRadius.tile), level = HvElevation.level3, liquid = true) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s32)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    // The year, with a small "Today" chip beside it once you have moved away from today.
                    Row(Modifier.height(ChipHeight), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            month.year.toString(),
                            style = HvType.eyebrow.copy(color = RedInk),
                        )
                        if (selected != today || month != YearMonth.from(today)) {
                            Spacer(Modifier.width(HvSpace.s12))
                            TodayChip(onClick = { onPick(today) })
                        }
                    }
                    Text(
                        month.month.getDisplayName(TextStyle.FULL, locale),
                        style = HvType.title1.copy(color = Ink, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                GlyphButton(Glyph.ChevronLeft, stringResource(R.string.cal_previous_month), { onMonth(month.minusMonths(1)) }, size = MonthButtonSize, tint = Ink, glass = true)
                Spacer(Modifier.width(HvSpace.s12))
                GlyphButton(Glyph.ChevronRight, stringResource(R.string.cal_next_month), { onMonth(month.plusMonths(1)) }, size = MonthButtonSize, tint = Ink, glass = true)
            }
            Spacer(Modifier.height(HvSpace.s24))
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    Text(
                        java.time.DayOfWeek.SUNDAY.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale).uppercase(),
                        style = HvType.eyebrowCompact.copy(color = MutedInk),
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(HvSpace.s8))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(HvSpace.s8))

            // The grid slides left or right when the month changes.
            AnimatedContent(
                targetState = month,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(HvMotion.nav(lite)) { it / 4 * dir } + fadeIn(HvMotion.effect(lite)))
                        .togetherWith(slideOutHorizontally(HvMotion.nav(lite)) { -it / 4 * dir } + fadeOut(HvMotion.effect(lite)))
                },
                modifier = Modifier.weight(1f),
                label = "month",
            ) { m ->
                MonthGrid(m, today, selected, days, onPick)
            }
        }
    }
}

/** The chip is drawn [ChipHeight] tall to sit on the year line; the box round it gives a 48 dp touch area. */
@Composable
private fun TodayChip(onClick: () -> Unit) {
    Box(Modifier.requiredHeight(ChipTouchHeight).pressScale(onClick), contentAlignment = Alignment.Center) {
        Tag(stringResource(R.string.cal_today), Accent.Red, Modifier.height(ChipHeight))
    }
}

/** 6 rows of 7 days, weeks start on Sunday. The selected day's week sits on a faint band. */
@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, selected: LocalDate, days: DayEvents, onPick: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val gridStart = first.minusDays((first.dayOfWeek.value % 7).toLong())
    Column(Modifier.fillMaxSize()) {
        for (row in 0 until 6) {
            val rowStart = gridStart.plusDays(row * 7L)
            val holdsSelected = !selected.isBefore(rowStart) && selected.isBefore(rowStart.plusDays(7))
            Row(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = GridRowInset)
                    .clip(RoundedCornerShape(HvRadius.inner))
                    .then(if (holdsSelected) Modifier.background(FillSubtle) else Modifier),
            ) {
                for (col in 0 until 7) {
                    val date = rowStart.plusDays(col.toLong())
                    DayCell(date, YearMonth.from(date) == month, date == today, date == selected, days[date], onPick)
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    date: LocalDate,
    inMonth: Boolean,
    today: Boolean,
    selected: Boolean,
    events: List<CalendarEvent>,
    onPick: (LocalDate) -> Unit,
) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(onClick = { onPick(date) }, haptic = Haptic.Tick)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val disc = when {
            today -> Modifier.hvShadow(HvElevation.level2, CircleShape, onDark = false).background(RedFill, CircleShape)
            selected -> Modifier
                .hvShadow(HvElevation.level2, CircleShape, onDark = false)
                .background(SelectedFill, CircleShape)
                .border(1.dp, SelectedFill, CircleShape)
            else -> Modifier
        }
        Box(Modifier.size(DayDiscSize).then(disc), contentAlignment = Alignment.Center) {
            Text(
                date.dayOfMonth.toString(),
                style = HvType.body.copy(
                    fontWeight = if (today || selected) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        today -> OnRed
                        selected -> OnSelected
                        inMonth -> Ink
                        else -> FaintInk
                    },
                ),
            )
        }
        Spacer(Modifier.height(HvSpace.s4))
        EventDots(events, Modifier.alpha(if (inMonth) 1f else 0.4f))
    }
}

/** Up to three small dots in the colours of the day's (not cancelled) events. Keeps its height when empty. */
@Composable
private fun EventDots(events: List<CalendarEvent>, modifier: Modifier = Modifier) {
    val colors = events.filterNot { it.cancelled }.map { Color(it.color) }.distinct().take(3)
    Row(modifier.height(EventDotSize), horizontalArrangement = Arrangement.spacedBy(HvSpace.s4)) {
        for (c in colors) Box(Modifier.size(EventDotSize).background(c, CircleShape))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Day pane

@Composable
private fun DayPane(
    selected: LocalDate,
    today: LocalDate,
    days: DayEvents,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier,
    /** Upright: the heading is drawn above the month instead, and there is no week capsule: only the events. */
    compact: Boolean = false,
) {
    val lite = !LocalAppSettings.current.blurEnabled
    Column(modifier) {
        if (!compact) {
            DayHeading(selected, today, days)
            Spacer(Modifier.height(HvSpace.s24))
            WeekCapsule(selected, today, days, onPick)
            Spacer(Modifier.height(HvSpace.s24))
        }

        AnimatedContent(
            targetState = selected,
            transitionSpec = { fadeIn(HvMotion.effect(lite)) togetherWith fadeOut(HvMotion.effect(lite)) },
            modifier = Modifier.weight(1f),
            label = "day",
        ) { day ->
            // [day] can be the outgoing day while the two cross-fade; the cache makes both lookups free.
            val dayEvents = days[day]
            if (dayEvents.isEmpty()) {
                EmptyDay(days.hasAccess)
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().fadeBottom(),
                    verticalArrangement = Arrangement.spacedBy(HvSpace.s12),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = HvSpace.s48),
                ) {
                    itemsIndexed(dayEvents, key = { _, e -> e.id }) { i, e -> EventCard(e, Modifier.staggerIn(i)) }
                }
            }
        }
    }
}

/** The day's heading: "TODAY · TUESDAY", the big date, and the time with the day's event count on the right. */
@Composable
private fun DayHeading(selected: LocalDate, today: LocalDate, days: DayEvents) {
    val time by rememberTimeText()
    val formats = LocalCalendarFormats.current
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(
                relativeName(selected, today).uppercase(),
                style = HvType.eyebrow.copy(color = RedInk),
            )
            Text(
                selected.format(formats.dayMonth),
                style = HvType.display.copy(color = Ink),
                maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(time, style = HvType.title2.copy(color = Ink))
            Text(summary(days[selected]), style = HvType.caption.copy(color = MutedInk))
        }
    }
}

/** Fades the bottom 48 dp to transparent, so a list that runs off the panel ends softly instead of being cut. */
private fun Modifier.fadeBottom(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = HvSpace.s48.toPx()
        // A mask, not a colour: black keeps the content, transparent fades it.
        drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
            topLeft = Offset(0f, size.height - fade),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun relativeName(date: LocalDate, today: LocalDate): String {
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, LocalCalendarFormats.current.locale)
    return when (ChronoUnit.DAYS.between(today, date)) {
        0L -> stringResource(R.string.cal_relative_today, weekday)
        1L -> stringResource(R.string.cal_relative_tomorrow, weekday)
        -1L -> stringResource(R.string.cal_relative_yesterday, weekday)
        else -> if (date.year != today.year) stringResource(R.string.cal_weekday_year, weekday, date.year) else weekday
    }
}

@Composable
private fun summary(events: List<CalendarEvent>): String {
    val live = events.count { !it.cancelled }
    val cancelled = events.size - live
    // English plurals have no "zero" form, so nothing at all is its own line.
    val base = if (live == 0) {
        stringResource(R.string.cal_nothing_scheduled)
    } else {
        pluralStringResource(R.plurals.cal_events, live, live)
    }
    return if (cancelled > 0) pluralStringResource(R.plurals.cal_with_cancelled, cancelled, base, cancelled) else base
}

/**
 * The selected day's week as one glass capsule: seven equal segments ("SUN" over the number) and a white thumb
 * that slides to the selected day. Today's number is red. Deliberately not circles, so it can't be mistaken for
 * a second month grid.
 */
@Composable
private fun WeekCapsule(selected: LocalDate, today: LocalDate, days: DayEvents, onPick: (LocalDate) -> Unit) {
    val weekStart = selected.minusDays((selected.dayOfWeek.value % 7).toLong())
    val index = selected.dayOfWeek.value % 7
    val lite = !LocalAppSettings.current.blurEnabled
    GlassTile(
        Modifier.fillMaxWidth().height(WeekHeight),
        shape = HvRadius.full,
        level = HvElevation.level1,
        liquid = true,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(WeekInset)) {
            val segment = maxWidth / 7
            val thumbX by animateDpAsState(segment * index, HvMotion.toggle(lite), label = "thumb")
            Box(
                Modifier
                    .offset(x = thumbX)
                    .width(segment)
                    .fillMaxHeight()
                    .hvShadow(HvElevation.level2, HvRadius.full, onDark = false)
                    .background(SelectedFill.copy(alpha = 0.92f), HvRadius.full)
                    .border(1.dp, SelectedFill, HvRadius.full),
            )
            Row(Modifier.fillMaxSize()) {
                for (i in 0 until 7) {
                    val date = weekStart.plusDays(i.toLong())
                    WeekSegment(date, date == today, date == selected, days[date]) { onPick(date) }
                }
            }
        }
    }
}

private val WeekHeight = 92.dp
/** Gap between the capsule's rim and its thumb. */
private val WeekInset = 6.dp

@Composable
private fun RowScope.WeekSegment(date: LocalDate, today: Boolean, selected: Boolean, events: List<CalendarEvent>, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(onClick = onClick, haptic = Haptic.Tick)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalCalendarFormats.current.locale).uppercase(),
            style = HvType.eyebrowCompact.copy(
                color = when {
                    selected && today -> RedOnSelected
                    selected -> OnSelected.copy(alpha = 0.7f)
                    today -> RedInk
                    else -> MutedInk
                },
            ),
        )
        Text(
            date.dayOfMonth.toString(),
            style = HvType.headline.copy(
                color = when {
                    selected && today -> RedOnSelected
                    selected -> OnSelected
                    today -> RedInk
                    else -> Ink
                },
                fontWeight = if (selected || today) FontWeight.Bold else FontWeight.Medium,
            ),
        )
        Spacer(Modifier.height(HvSpace.s4))
        EventDots(events)
    }
}

@Composable
private fun EmptyDay(hasAccess: Boolean) {
    val ask = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    GlassTile(
        Modifier.fillMaxWidth().height(EventHeight),
        onClick = if (hasAccess) null else ({ ask.ask(com.diy.homeview.ui.kit.PermissionKind.Calendar) }),
        shape = RoundedCornerShape(HvRadius.card),
        liquid = true,
    ) {
        Text(
            stringResource(if (hasAccess) R.string.cal_empty_day else R.string.cal_allow_access),
            style = HvType.body.copy(color = MutedInk),
            modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = HvSpace.s32),
        )
    }
}

private val EventHeight = 96.dp
/** The colour capsule on an event card, and the thinner one on a next-day row. */
private val EventBarWidth = 6.dp
private val EventBarHeight = 52.dp
private val CompactBarWidth = 5.dp
private val CompactBarHeight = 40.dp

/**
 * One event: a liquid-glass card washed very lightly in its calendar's colour. Start and end time in their own
 * column, a rounded colour capsule, then the title and how long it lasts. All-day events show an "All day" chip in
 * place of the times; cancelled ones go grey, struck through, with a "Cancelled" tag.
 */
@Composable
private fun EventCard(event: CalendarEvent, modifier: Modifier = Modifier) {
    val base = Color(event.color)
    val accent = if (event.cancelled) FaintInk else base
    GlassTile(
        modifier.fillMaxWidth().height(EventHeight),
        shape = RoundedCornerShape(HvRadius.card),
        tint = if (event.cancelled) Color.Transparent else base.copy(alpha = 0.07f),
        liquid = true,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = HvSpace.s24), verticalAlignment = Alignment.CenterVertically) {
            TimeColumn(event, accent)
            Box(Modifier.width(EventBarWidth).height(EventBarHeight).background(accent, HvRadius.full))
            Spacer(Modifier.width(HvSpace.s16))
            Column(Modifier.weight(1f)) {
                Text(
                    event.title,
                    style = HvType.headline.copy(
                        color = if (event.cancelled) MutedInk else Ink,
                        textDecoration = if (event.cancelled) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // All-day events already say so in the time column.
                if (!event.allDay && event.start != null) {
                    Text(detail(event), style = HvType.caption.copy(color = if (event.cancelled) FaintInk else MutedInk), maxLines = 1)
                }
            }
            if (event.cancelled) {
                Spacer(Modifier.width(HvSpace.s12))
                Tag(stringResource(R.string.cal_cancelled), MutedInk, FillSubtle)
            }
        }
    }
}

@Composable
private fun TimeColumn(event: CalendarEvent, accent: Color) {
    val formats = LocalCalendarFormats.current
    Column(Modifier.width(TimeColumnWidth), verticalArrangement = Arrangement.Center) {
        if (event.allDay || event.start == null) {
            Tag(stringResource(R.string.cal_all_day), if (event.cancelled) MutedInk else accent, accent.copy(alpha = 0.14f))
        } else {
            val ink = if (event.cancelled) FaintInk else Ink
            Row(verticalAlignment = Alignment.Bottom) {
                Text(event.start.format(formats.time), style = HvType.label.copy(color = ink))
                // A 24-hour clock has no AM/PM, so nothing follows the time.
                formats.amPm?.let { amPm ->
                    Spacer(Modifier.width(HvSpace.s4))
                    Text(event.start.format(amPm), style = HvType.micro.copy(color = if (event.cancelled) FaintInk else MutedInk))
                }
            }
            event.end?.let {
                Text(formats.clock(it), style = HvType.caption.copy(color = FaintInk))
            }
        }
    }
}

private val TimeColumnWidth = 120.dp

@Composable
private fun detail(event: CalendarEvent): String {
    if (event.allDay || event.start == null) return stringResource(R.string.cal_all_day)
    val end = event.end ?: return stringResource(R.string.cal_starts_at, LocalCalendarFormats.current.clock(event.start))
    val minutes = ChronoUnit.MINUTES.between(event.start, end).toInt()
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        minutes < 60 -> pluralStringResource(R.plurals.cal_duration_minutes, minutes, minutes)
        rest == 0 -> pluralStringResource(R.plurals.cal_duration_hours, hours, hours)
        else -> stringResource(
            R.string.cal_duration_hours_minutes,
            pluralStringResource(R.plurals.cal_duration_hours, hours, hours),
            pluralStringResource(R.plurals.cal_duration_minutes, rest, rest),
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Next day (wide screens)

/** The day after the selected one, as compact rows in a second glass panel. */
@Composable
private fun NextDayPanel(day: LocalDate, today: LocalDate, days: DayEvents, modifier: Modifier) {
    val events = days[day]
    GlassTile(modifier, shape = RoundedCornerShape(HvRadius.tile), level = HvElevation.level3, liquid = true) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s32)) {
            Text(
                stringResource(if (day == today.plusDays(1)) R.string.cal_tomorrow else R.string.cal_next_day).uppercase(),
                style = HvType.eyebrow.copy(color = RedInk),
            )
            Text(
                day.format(LocalCalendarFormats.current.weekdayDay),
                style = HvType.title2.copy(color = Ink),
            )
            Spacer(Modifier.height(HvSpace.s24))
            if (events.isEmpty()) {
                Text(stringResource(R.string.cal_nothing_scheduled), style = HvType.body.copy(color = MutedInk))
            } else {
                Column {
                    events.forEachIndexed { i, e ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = HvSpace.s12).height(1.dp).background(Hairline))
                        CompactRow(e, Modifier.staggerIn(i))
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactRow(event: CalendarEvent, modifier: Modifier = Modifier) {
    val accent = if (event.cancelled) FaintInk else Color(event.color)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(CompactBarWidth).height(CompactBarHeight).background(accent, HvRadius.full))
        Spacer(Modifier.width(HvSpace.s16))
        Column(Modifier.weight(1f)) {
            Text(
                event.title,
                style = HvType.label.copy(
                    color = if (event.cancelled) MutedInk else Ink,
                    textDecoration = if (event.cancelled) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (event.allDay || event.start == null) stringResource(R.string.cal_all_day) else LocalCalendarFormats.current.clock(event.start),
                style = HvType.caption.copy(color = MutedInk),
            )
        }
    }
}

@Preview(widthDp = 1280, heightDp = 800, name = "Calendar")
@Composable
private fun CalendarPreview() {
    HomeViewTheme { DesignCanvas { CalendarScreen() } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Calendar S23")
@Composable
private fun CalendarS23Preview() {
    HomeViewTheme { DesignCanvas { CalendarScreen() } }
}
