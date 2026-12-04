package com.uncamporojo.hipatia.domain.club

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ClubCalendarUtilsTest {

    @Test
    fun buildMonthGrid_computesSpanishTitleDaysAndMondayOffset() {
        val nov2026 = ClubCalendarUtils.buildMonthGrid(YearMonth.of(2026, 11))

        assertEquals("Noviembre 2026", nov2026.title)
        assertEquals(30, nov2026.daysInMonth)
        assertEquals(6, nov2026.startOffsetMondayZero)

        val dec2026 = ClubCalendarUtils.buildMonthGrid(YearMonth.of(2026, 12))
        assertEquals("Diciembre 2026", dec2026.title)
        assertEquals(31, dec2026.daysInMonth)
        assertEquals(1, dec2026.startOffsetMondayZero)
    }

    @Test
    fun resolveYearMonth_prefersIsoYearMonthAndFallsBackToMonthLabel() {
        assertEquals(
            YearMonth.of(2027, 2),
            ClubCalendarUtils.resolveYearMonth("2027-02", "Noviembre", fallbackYear = 2026)
        )
        assertEquals(
            YearMonth.of(2026, 11),
            ClubCalendarUtils.resolveYearMonth("", "Noviembre", fallbackYear = 2026)
        )
        assertEquals(
            YearMonth.of(2027, 1),
            ClubCalendarUtils.resolveYearMonth("", "Ene 2027", fallbackYear = 2026)
        )
    }

    @Test
    fun findNextUpcomingEvent_returnsClosestEventOnOrAfterTodaySortedByDate() {
        val events = listOf(
            CalendarEventSchedule(id = "past", yearMonth = "2026-11", dayOfMonth = 15),
            CalendarEventSchedule(id = "next-month", yearMonth = "2026-12", dayOfMonth = 5),
            CalendarEventSchedule(id = "today", yearMonth = "2026-11", dayOfMonth = 30),
            CalendarEventSchedule(id = "invalid-day", yearMonth = "2026-11", dayOfMonth = 31)
        )

        val next = ClubCalendarUtils.findNextUpcomingEvent(events, LocalDate.of(2026, 11, 30))
        assertEquals("today", next?.id)

        val afterToday = ClubCalendarUtils.findNextUpcomingEvent(events, LocalDate.of(2026, 12, 1))
        assertEquals("next-month", afterToday?.id)

        val none = ClubCalendarUtils.findNextUpcomingEvent(events, LocalDate.of(2027, 1, 1))
        assertNull(none)
    }
}
