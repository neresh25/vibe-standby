package com.diy.homeview.data.calendar

import java.time.LocalDate
import java.time.LocalTime

/** [color] is an ARGB value, the colour of the calendar the event belongs to. */
data class CalendarEvent(
    val id: String,
    val title: String,
    val start: LocalTime?,
    val end: LocalTime?,
    val allDay: Boolean,
    val color: Long,
    val cancelled: Boolean = false,
)

/** All-day events first, then the timed ones that have not finished yet. At most three, cancelled ones left out. */
fun upNextEvents(events: List<CalendarEvent>, now: LocalTime): List<CalendarEvent> =
    events
        .filter { !it.cancelled && (it.allDay || (it.end ?: it.start ?: LocalTime.MAX) > now) }
        .take(3)

/** One row of the Up Next widget: an event, and whether it is tomorrow's. */
class UpNextRow(val event: CalendarEvent, val tomorrow: Boolean)

/** Up to three rows: what is left today, then tomorrow's events, so the widget is never half empty. */
fun upNextRows(repo: CalendarRepository, today: java.time.LocalDate, now: LocalTime): List<UpNextRow> {
    val rows = upNextEvents(repo.eventsOn(today), now).map { UpNextRow(it, false) }
    if (rows.size >= 3) return rows
    val more = repo.eventsOn(today.plusDays(1)).filter { !it.cancelled }.take(3 - rows.size).map { UpNextRow(it, true) }
    return rows + more
}

/** Screens only talk to this interface. A real calendar service (Google, Outlook or iCloud) can come after v1. */
interface CalendarRepository {
    fun eventsOn(date: LocalDate): List<CalendarEvent>

    /** Goes up whenever the events change. Read it while composing (or use it as a remember key) to refresh. */
    val revision: Int get() = 0

    /** False when the device calendar cannot be read (permission not given). Sample data is always true. */
    val hasAccess: Boolean get() = true
}

private const val Blue = 0xFF3478F6
private const val Green = 0xFF34C759
private const val Purple = 0xFFAF52DE
private const val Orange = 0xFFFF9F0A
private const val Red = 0xFFFF3B30

/**
 * Made-up events. Every day gets a few, chosen from the date, so any day you open is not empty.
 * Today always has one of each kind (timed, cancelled and all-day) so every card style is visible.
 */
class SampleCalendarRepository : CalendarRepository {

    override fun eventsOn(date: LocalDate): List<CalendarEvent> {
        val key = date.toEpochDay().toInt()
        val events = mutableListOf<CalendarEvent>()
        if (date == LocalDate.now() || key % 5 == 0) {
            events += CalendarEvent("$key-allday", "Family birthday", null, null, true, Orange)
        }
        events += CalendarEvent("$key-standup", "Stand-up", LocalTime.of(9, 0), LocalTime.of(9, 30), false, Blue)
        if (date == LocalDate.now() || key % 2 == 0) {
            events += CalendarEvent("$key-lunch", "Lunch with Amma", LocalTime.of(12, 30), LocalTime.of(13, 30), false, Green)
        }
        if (date == LocalDate.now() || key % 3 == 0) {
            events += CalendarEvent("$key-dentist", "Dentist", LocalTime.of(15, 0), LocalTime.of(16, 0), false, Red, cancelled = true)
        }
        if (key % 2 == 1) {
            events += CalendarEvent("$key-gym", "Gym", LocalTime.of(18, 0), LocalTime.of(19, 0), false, Purple)
        }
        return events.sortedWith(compareBy({ !it.allDay }, { it.start }))
    }
}
