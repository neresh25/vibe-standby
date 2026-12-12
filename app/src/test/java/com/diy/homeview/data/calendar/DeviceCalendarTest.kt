package com.diy.homeview.data.calendar

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCalendarTest {
    private val colombo = ZoneId.of("Asia/Colombo") // UTC+5:30, so a UTC date and a local date can differ

    private fun ms(date: LocalDate, time: LocalTime, zone: ZoneId) = date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun timedEventLandsOnItsLocalDay() {
        val d = LocalDate.of(2026, 11, 20)
        val row = RawInstance(1, "Stand-up", ms(d, LocalTime.of(9, 0), colombo), ms(d, LocalTime.of(9, 30), colombo), false, 0xFF3478F6.toInt(), false)
        val days = instancesToDays(listOf(row), colombo)
        val e = days.getValue(d).single()
        assertEquals("Stand-up", e.title)
        assertEquals(LocalTime.of(9, 0), e.start)
        assertEquals(LocalTime.of(9, 30), e.end)
        assertEquals(0xFF3478F6L, e.color)
    }

    @Test
    fun allDayEventUsesUtcDatesNotLocal() {
        val d = LocalDate.of(2026, 11, 20)
        // Providers store an all-day event as UTC midnight to UTC midnight (exclusive end).
        val begin = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val days = instancesToDays(listOf(RawInstance(2, "Birthday", begin, end, true, 0, false)), colombo)
        assertEquals(setOf(d), days.keys)
        assertTrue(days.getValue(d).single().allDay)
    }

    @Test
    fun multiDayAllDayEventCoversEveryDay() {
        val d = LocalDate.of(2026, 12, 24)
        val begin = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = d.plusDays(3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val days = instancesToDays(listOf(RawInstance(3, "Holiday", begin, end, true, 0, false)), colombo)
        assertEquals(setOf(d, d.plusDays(1), d.plusDays(2)), days.keys)
    }

    @Test
    fun eventEndingAtMidnightStaysOnItsDay() {
        val d = LocalDate.of(2026, 11, 20)
        val row = RawInstance(4, "Late", ms(d, LocalTime.of(22, 0), colombo), ms(d.plusDays(1), LocalTime.MIDNIGHT, colombo), false, 0, false)
        assertEquals(setOf(d), instancesToDays(listOf(row), colombo).keys)
    }

    @Test
    fun eventCrossingMidnightShowsOnBothDays() {
        val d = LocalDate.of(2026, 11, 20)
        val row = RawInstance(5, "Night shift", ms(d, LocalTime.of(23, 0), colombo), ms(d.plusDays(1), LocalTime.of(2, 0), colombo), false, 0, false)
        val days = instancesToDays(listOf(row), colombo)
        assertEquals(LocalTime.of(23, 0), days.getValue(d).single().start)
        assertEquals(LocalTime.MIDNIGHT, days.getValue(d.plusDays(1)).single().start)
        assertEquals(LocalTime.of(2, 0), days.getValue(d.plusDays(1)).single().end)
    }

    @Test
    fun cancelledAndUntitledAreKept() {
        val d = LocalDate.of(2026, 11, 20)
        val row = RawInstance(6, null, ms(d, LocalTime.of(10, 0), colombo), ms(d, LocalTime.of(11, 0), colombo), false, 0, true)
        val e = instancesToDays(listOf(row), colombo).getValue(d).single()
        assertEquals("(No title)", e.title)
        assertTrue(e.cancelled)
    }

    @Test
    fun allDayComesFirstThenByStart() {
        val d = LocalDate.of(2026, 11, 20)
        val late = RawInstance(7, "Late", ms(d, LocalTime.of(15, 0), colombo), ms(d, LocalTime.of(16, 0), colombo), false, 0, false)
        val early = RawInstance(8, "Early", ms(d, LocalTime.of(8, 0), colombo), ms(d, LocalTime.of(9, 0), colombo), false, 0, false)
        val day = RawInstance(9, "All day", d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), true, 0, false)
        val titles = instancesToDays(listOf(late, early, day), colombo).getValue(d).map { it.title }
        assertEquals(listOf("All day", "Early", "Late"), titles)
    }
}

class DeviceCalendarDuplicateTest {
    @Test
    fun sameEventFromTwoCalendarsShowsOnce() {
        val zone = ZoneId.of("Asia/Colombo")
        val begin = LocalDate.of(2026, 11, 22).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = begin + 86_400_000L
        val rows = listOf(
            RawInstance(10, "Poya Day", begin, end, true, 1, false),
            RawInstance(11, "Poya Day", begin, end, true, 2, false),
            RawInstance(12, "Poya Day", begin, end, true, 3, false),
        )
        assertEquals(1, instancesToDays(rows, zone).getValue(LocalDate.of(2026, 11, 22)).size)
    }
}
