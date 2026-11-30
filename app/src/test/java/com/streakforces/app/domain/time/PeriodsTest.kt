package com.streakforces.app.domain.time

import com.streakforces.app.domain.model.GoalPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class PeriodsTest {

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

    @Test
    fun `week starts on the chosen first day`() {
        val thursday = d(12, 3)
        assertEquals(d(11, 28), thursday.startOfWeek(DayOfWeek.SATURDAY))
        assertEquals(d(11, 29), thursday.startOfWeek(DayOfWeek.SUNDAY))
        assertEquals(d(11, 30), thursday.startOfWeek(DayOfWeek.MONDAY))
        // A date that is itself the first day starts its own week.
        assertEquals(d(11, 30), d(11, 30).startOfWeek(DayOfWeek.MONDAY))
    }

    @Test
    fun `week across the year end`() {
        val week = calendarPeriod(d(1, 1, 2027), GoalPeriod.WEEK, DayOfWeek.MONDAY)
        assertEquals(DateRange(d(12, 28), d(1, 3, 2027)), week)
    }

    @Test
    fun `months have the right length, including leap Februaries`() {
        assertEquals(DateRange(d(2, 1, 2028), d(2, 29, 2028)), calendarPeriod(d(2, 15, 2028), GoalPeriod.MONTH, DayOfWeek.MONDAY))
        assertEquals(DateRange(d(2, 1, 2027), d(2, 28, 2027)), calendarPeriod(d(2, 28, 2027), GoalPeriod.MONTH, DayOfWeek.MONDAY))
        assertEquals(DateRange(d(12, 1), d(12, 31)), calendarPeriod(d(12, 31), GoalPeriod.MONTH, DayOfWeek.MONDAY))
    }

    @Test
    fun `a day period is just that day`() {
        assertEquals(DateRange(d(2, 29, 2028), d(2, 29, 2028)), calendarPeriod(d(2, 29, 2028), GoalPeriod.DAY, DayOfWeek.SUNDAY))
    }

    @Test
    fun `date range includes both ends`() {
        val range = DateRange(d(11, 1), d(11, 30))
        assertTrue(d(11, 1) in range)
        assertTrue(d(11, 30) in range)
        assertFalse(d(12, 1) in range)
    }

    @Test
    fun `first day of week follows the region`() {
        assertEquals(DayOfWeek.SUNDAY, regionalFirstDayOfWeek(Locale.US))
        assertEquals(DayOfWeek.MONDAY, regionalFirstDayOfWeek(Locale.GERMANY))
    }
}
