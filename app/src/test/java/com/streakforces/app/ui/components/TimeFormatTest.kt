package com.streakforces.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TimeFormatTest {

    private val today = LocalDate.of(2026, 11, 28)
    private fun short(date: LocalDate) = formatShortDate(date, today, "Today", "Yesterday")

    @Test
    fun `dates near today read naturally`() {
        assertEquals("Today", short(today))
        assertEquals("Yesterday", short(today.minusDays(1)))
        assertEquals("Thu, Nov 26", short(today.minusDays(2)))
        assertEquals("Wed, Dec 31, 2025", short(LocalDate.of(2025, 12, 31)))
    }

    @Test
    fun `yesterday across the new year`() {
        assertEquals("Yesterday", formatShortDate(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1), "Today", "Yesterday"))
    }

    @Test
    fun `times follow the phone's 12 or 24 hour setting`() {
        assertEquals("6:05 PM", formatTime(LocalTime.of(18, 5), is24Hour = false))
        assertEquals("12:00 AM", formatTime(LocalTime.MIDNIGHT, is24Hour = false))
        assertEquals("18:05", formatTime(LocalTime.of(18, 5), is24Hour = true))
        assertEquals("00:00", formatTime(LocalTime.MIDNIGHT, is24Hour = true))
    }

    @Test
    fun `month titles, weekday names and short dates are always English`() {
        assertEquals("November 2026", formatMonthTitle(java.time.YearMonth.of(2026, 11)))
        assertEquals("February 2028", formatMonthTitle(java.time.YearMonth.of(2028, 2)))
        assertEquals("Sat", formatWeekdayShort(java.time.DayOfWeek.SATURDAY))
        assertEquals("Dec 5", formatMonthDay(LocalDate.of(2026, 12, 5), today))
        assertEquals("Jan 3, 2027", formatMonthDay(LocalDate.of(2027, 1, 3), today))
    }
}
