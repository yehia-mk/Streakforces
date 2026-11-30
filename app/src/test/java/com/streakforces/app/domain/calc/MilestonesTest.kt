package com.streakforces.app.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MilestonesTest {

    private fun d(year: Int, month: Int, day: Int): LocalDate = LocalDate.of(year, month, day)

    @Test
    fun `badge dates for a mid-month start`() {
        val start = d(2026, 1, 15)
        assertEquals(
            listOf(
                d(2026, 1, 16), d(2026, 1, 18), d(2026, 1, 22), d(2026, 1, 29),
                d(2026, 2, 15), d(2026, 4, 15), d(2026, 7, 15), d(2027, 1, 15),
            ),
            Milestone.entries.map { it.reachedOn(start) },
        )
    }

    @Test
    fun `one month from the 31st lands on the last day of a shorter month`() {
        assertEquals(d(2027, 2, 28), Milestone.MONTH_1.reachedOn(d(2027, 1, 31)))
        assertEquals(d(2028, 2, 29), Milestone.MONTH_1.reachedOn(d(2028, 1, 31)))
        assertEquals(d(2026, 11, 30), Milestone.MONTH_1.reachedOn(d(2026, 10, 31)))
    }

    @Test
    fun `one year from a leap day is February 28`() {
        assertEquals(d(2029, 2, 28), Milestone.YEAR_1.reachedOn(d(2028, 2, 29)))
        assertEquals(d(2028, 8, 29), Milestone.MONTHS_6.reachedOn(d(2028, 2, 29)))
    }

    @Test
    fun `latest and next badges`() {
        val start = d(2026, 11, 25)
        assertNull(Milestone.latest(start, start))
        assertEquals(Milestone.DAY_1, Milestone.next(start, start))

        assertEquals(Milestone.DAY_1, Milestone.latest(start, d(2026, 11, 27)))
        assertEquals(Milestone.DAYS_3, Milestone.latest(start, d(2026, 11, 28)))
        assertEquals(Milestone.WEEK_1, Milestone.next(start, d(2026, 11, 28)))

        assertEquals(Milestone.MONTH_1, Milestone.latest(start, d(2026, 12, 25)))
        assertEquals(Milestone.WEEKS_2, Milestone.latest(start, d(2026, 12, 24)))
    }

    @Test
    fun `every badge earned after a year`() {
        val start = d(2025, 11, 28)
        assertEquals(Milestone.entries, Milestone.reached(start, d(2026, 11, 28)))
        assertEquals(Milestone.YEAR_1, Milestone.latest(start, d(2030, 1, 1)))
        assertNull(Milestone.next(start, d(2026, 11, 28)))
    }

    @Test
    fun `badge list shows earned and upcoming badges with their dates`() {
        val start = d(2026, 1, 31)
        val all = Milestone.all(start, today = d(2026, 2, 10))
        assertEquals(Milestone.entries, all.map { it.milestone })
        assertEquals(
            listOf(true, true, true, false, false, false, false, false),
            all.map { it.isEarned },
        )
        assertEquals(d(2026, 2, 7), all[2].date) // 1 week
        assertEquals(d(2026, 2, 14), all[3].date) // 2 weeks, upcoming
        assertEquals(d(2026, 2, 28), all[4].date) // 1 month from Jan 31
        assertEquals(d(2027, 1, 31), all.last().date)
    }

    @Test
    fun `a badge is earned on its exact date`() {
        val start = d(2026, 11, 25)
        assertTrue(Milestone.all(start, d(2026, 11, 28)).single { it.milestone == Milestone.DAYS_3 }.isEarned)
        assertFalse(Milestone.all(start, d(2026, 11, 27)).single { it.milestone == Milestone.DAYS_3 }.isEarned)
        assertTrue(Milestone.all(start, start).none { it.isEarned })
    }
}
