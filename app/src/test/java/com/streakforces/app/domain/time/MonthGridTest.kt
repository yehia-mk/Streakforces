package com.streakforces.app.domain.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate
import java.time.YearMonth

class MonthGridTest {

    private fun d(year: Int, month: Int, day: Int): LocalDate = LocalDate.of(year, month, day)

    @Test
    fun `every row is a full week starting on the chosen day`() {
        for (first in listOf(SATURDAY, SUNDAY, MONDAY)) {
            val grid = monthGrid(YearMonth.of(2026, 11), first)
            for (week in grid) {
                assertEquals(7, week.size)
                assertEquals(first, week.first().dayOfWeek)
                week.zipWithNext { a, b -> assertEquals(a.plusDays(1), b) }
            }
        }
    }

    @Test
    fun `November 2026 with Monday first starts on Oct 26 and ends on Dec 6`() {
        val grid = monthGrid(YearMonth.of(2026, 11), MONDAY)
        assertEquals(6, grid.size) // Nov 1 is a Sunday, Nov 30 a Monday
        assertEquals(d(2026, 10, 26), grid.first().first())
        assertEquals(d(2026, 12, 6), grid.last().last())
    }

    @Test
    fun `the same month with Sunday first needs only 5 rows`() {
        val grid = monthGrid(YearMonth.of(2026, 11), SUNDAY)
        assertEquals(5, grid.size)
        assertEquals(d(2026, 11, 1), grid.first().first())
        assertEquals(d(2026, 12, 5), grid.last().last())
    }

    @Test
    fun `a 28-day February starting on the first weekday fills exactly 4 rows`() {
        // Feb 1, 2026 is a Sunday.
        val grid = monthGrid(YearMonth.of(2026, 2), SUNDAY)
        assertEquals(4, grid.size)
        assertEquals(d(2026, 2, 1), grid.first().first())
        assertEquals(d(2026, 2, 28), grid.last().last())
    }

    @Test
    fun `leap February keeps the 29th`() {
        // Feb 1, 2028 is a Tuesday; Feb 29 a Tuesday too.
        val grid = monthGrid(YearMonth.of(2028, 2), MONDAY)
        assertEquals(5, grid.size)
        assertEquals(d(2028, 1, 31), grid.first().first())
        assertTrue(d(2028, 2, 29) in grid.last())
        assertEquals(d(2028, 3, 5), grid.last().last())
    }

    @Test
    fun `a 31-day month starting on the last weekday needs 6 rows`() {
        // Aug 1, 2026 is a Saturday: the last day of a Sunday-first week.
        val grid = monthGrid(YearMonth.of(2026, 8), SUNDAY)
        assertEquals(6, grid.size)
        assertEquals(d(2026, 7, 26), grid.first().first())
        assertEquals(d(2026, 9, 5), grid.last().last())
    }

    @Test
    fun `December runs into the next year and January starts in the old one`() {
        val december = monthGrid(YearMonth.of(2026, 12), MONDAY)
        assertEquals(listOf(d(2026, 12, 28), d(2026, 12, 29), d(2026, 12, 30), d(2026, 12, 31), d(2027, 1, 1), d(2027, 1, 2), d(2027, 1, 3)), december.last())

        val january = monthGrid(YearMonth.of(2027, 1), MONDAY)
        assertEquals(december.last(), january.first())
    }

    @Test
    fun `Saturday-first weeks`() {
        val grid = monthGrid(YearMonth.of(2026, 11), SATURDAY)
        assertEquals(d(2026, 10, 31), grid.first().first())
        assertEquals(d(2026, 12, 4), grid.last().last())
    }

    @Test
    fun `weekday headers follow the first day`() {
        assertEquals(SATURDAY, weekDays(SATURDAY).first())
        assertEquals(java.time.DayOfWeek.FRIDAY, weekDays(SATURDAY).last())
        assertEquals(java.time.DayOfWeek.SUNDAY, weekDays(MONDAY).last())
        assertEquals(7, weekDays(SUNDAY).toSet().size)
    }

    @Test
    fun `months between two months, across a year end`() {
        assertEquals(
            listOf(YearMonth.of(2026, 11), YearMonth.of(2026, 12), YearMonth.of(2027, 1)),
            monthsBetween(YearMonth.of(2026, 11), YearMonth.of(2027, 1)),
        )
        assertEquals(listOf(YearMonth.of(2026, 11)), monthsBetween(YearMonth.of(2026, 11), YearMonth.of(2026, 11)))
        assertEquals(emptyList<YearMonth>(), monthsBetween(YearMonth.of(2026, 11), YearMonth.of(2026, 10)))
    }
}
