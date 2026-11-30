package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.GoalPeriod.DAY
import com.streakforces.app.domain.model.GoalPeriod.MONTH
import com.streakforces.app.domain.model.GoalPeriod.WEEK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate

/** 2026-11-28 is a Saturday. Monday-first weeks: Nov 2–8, 9–15, 16–22, 23–29. */
class CompletionRateTest {

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

    private fun goal(from: LocalDate, period: GoalPeriod = DAY, times: Int = 1) = Goal(from, period, times)

    private fun days(from: LocalDate, to: LocalDate): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toSet()

    private fun rates(goals: List<Goal>, done: Set<LocalDate>, today: LocalDate = d(11, 28), firstDay: DayOfWeek = MONDAY) =
        CompletionRate.of(goals, done, today, firstDay)

    private fun pct(rate: Double?): Int? = rate?.let { CompletionRate.percent(it) }

    @Test
    fun `every-day habit scores done days out of finished days`() {
        val done = days(d(11, 1), d(11, 27)) - setOf(d(11, 5), d(11, 12), d(11, 20))
        val result = rates(listOf(goal(d(11, 1))), done)
        assertEquals(24.0 / 27, result.allTime!!, 1e-9) // today isn't judged yet
        assertEquals(89, pct(result.allTime))
    }

    @Test
    fun `today counts as soon as it's done`() {
        val done = days(d(11, 1), d(11, 28)) - setOf(d(11, 5), d(11, 12), d(11, 20))
        assertEquals(25.0 / 28, rates(listOf(goal(d(11, 1))), done).allTime!!, 1e-9)
    }

    @Test
    fun `weekly goals get partial credit, capped at 100 percent`() {
        val done = setOf(
            d(11, 2), d(11, 4), d(11, 6), // 3 of 3
            d(11, 9), d(11, 10), // 2 of 3
            d(11, 16), d(11, 17), d(11, 18), d(11, 19), d(11, 20), // 5 of 3 = 100%
            d(11, 23), // this week, not met yet: not judged
        )
        val result = rates(listOf(goal(d(11, 2), WEEK, 3)), done)
        assertEquals((1.0 + 2.0 / 3 + 1.0) / 3, result.allTime!!, 1e-9)
        assertEquals(89, pct(result.allTime))
    }

    @Test
    fun `this week counts once its goal is met`() {
        val done = setOf(d(11, 2), d(11, 3), d(11, 23), d(11, 24))
        val result = rates(listOf(goal(d(11, 9), WEEK, 2)), done)
        // Nov 2–8 (checked off before the habit existed): met. 9–15 (created): free pass.
        // 16–22: missed. 23–29: met already, so it counts.
        assertEquals(2.0 / 3, result.allTime!!, 1e-9)
    }

    @Test
    fun `an unmet creation week is a free pass and doesn't lower the rate`() {
        // Created Wednesday Nov 4: only 1 of 3 that week.
        val done = setOf(d(11, 5), d(11, 9), d(11, 11), d(11, 13))
        // Seen on Monday Nov 16: the week after it (Nov 9–15) met its goal.
        assertEquals(1.0, rates(listOf(goal(d(11, 4), WEEK, 3)), done, today = d(11, 16)).allTime!!, 1e-9)
    }

    @Test
    fun `a creation day that was done still counts`() {
        val result = rates(listOf(goal(d(11, 27))), setOf(d(11, 27)))
        assertEquals(1.0, result.allTime!!, 1e-9)
        assertEquals(1.0, result.last30Days!!, 1e-9)
    }

    @Test
    fun `a week cut short by a goal change is a free pass too`() {
        // Every day Nov 2–17, then 3 a week from Wednesday Nov 18: Nov 18–22 is a short week with 1 done.
        val goals = listOf(goal(d(11, 2)), goal(d(11, 18), WEEK, 3))
        val done = days(d(11, 2), d(11, 17)) + d(11, 19)
        assertEquals(1.0, rates(goals, done).allTime!!, 1e-9)
    }

    @Test
    fun `nothing to judge yet gives no rate`() {
        val result = rates(listOf(goal(d(11, 28))), emptySet())
        assertNull(result.allTime)
        assertNull(result.last30Days)
        assertNull(rates(emptyList(), emptySet()).allTime)
    }

    @Test
    fun `done today on the first day is 100 percent`() {
        assertEquals(100, pct(rates(listOf(goal(d(11, 28))), setOf(d(11, 28))).allTime))
    }

    @Test
    fun `last 30 days only looks at recent periods`() {
        // Created Sep 1, nothing done until Oct 30, then every day.
        val done = days(d(10, 30), d(11, 27))
        val result = rates(listOf(goal(d(9, 1))), done)
        // All time: Sep 2 – Nov 27 judged (Sep 1, the creation day, is a free pass) = 87 days, 29 done.
        assertEquals(29.0 / 87, result.allTime!!, 1e-9)
        // Last 30 days = Oct 30 – Nov 28; today isn't done yet, so 29 of 29.
        assertEquals(1.0, result.last30Days!!, 1e-9)
    }

    @Test
    fun `last 30 days includes a month that ended inside the window`() {
        // Monthly goal of 10 from Sep 1. September met, October 5 of 10, November still running.
        val done = days(d(9, 1), d(9, 10)) + days(d(10, 1), d(10, 5)) + days(d(11, 1), d(11, 3))
        val result = rates(listOf(goal(d(9, 1), MONTH, 10)), done)
        assertEquals(0.75, result.allTime!!, 1e-9)
        // October ended on Oct 31, inside Oct 30 – Nov 28; September didn't.
        assertEquals(0.5, result.last30Days!!, 1e-9)
    }

    @Test
    fun `the 30-day window edge`() {
        // Every day from Oct 1. Only Oct 29 is missed: it's day 31 back, just outside the window.
        val done = days(d(10, 1), d(11, 27)) - d(10, 29)
        val result = rates(listOf(goal(d(10, 1))), done)
        assertEquals(1.0, result.last30Days!!, 1e-9)

        // Oct 30 is the first day inside the window.
        val done2 = days(d(10, 1), d(11, 27)) - d(10, 30)
        assertEquals(28.0 / 29, rates(listOf(goal(d(10, 1))), done2).last30Days!!, 1e-9)
    }

    @Test
    fun `days checked off before the habit existed count, and gaps in between are missed`() {
        val done = setOf(d(11, 24), d(11, 26), d(11, 27))
        // Nov 24 done, 25 missed, 26 (created) done, 27 done; today not done yet.
        assertEquals(0.75, rates(listOf(goal(d(11, 26))), done).allTime!!, 1e-9)
    }

    @Test
    fun `leap day is a normal day`() {
        val done = setOf(d(2, 27, 2028), d(2, 28, 2028), d(3, 1, 2028))
        val result = rates(listOf(goal(d(2, 27, 2028))), done, today = d(3, 2, 2028))
        assertEquals(0.75, result.allTime!!, 1e-9) // Feb 29 missed
    }

    @Test
    fun `weeks across a year end with Sunday-first weeks`() {
        // 2 a week from Sunday Dec 20, 2026. Week Dec 27 – Jan 2 crosses the year end.
        val done = setOf(d(12, 20), d(12, 22), d(12, 31), d(1, 1, 2027))
        val result = rates(listOf(goal(d(12, 20), WEEK, 2)), done, today = d(1, 5, 2027), firstDay = SUNDAY)
        assertEquals(1.0, result.allTime!!, 1e-9)
    }

    @Test
    fun `flying west still counts the check-in made on the later date`() {
        // Checked off on Nov 28, then the time zone moved back to Nov 27.
        val result = rates(listOf(goal(d(11, 26))), setOf(d(11, 26), d(11, 27), d(11, 28)), today = d(11, 27))
        assertEquals(1.0, result.allTime!!, 1e-9)
    }

    @Test
    fun `percent rounds to a whole number`() {
        assertEquals(67, CompletionRate.percent(2.0 / 3))
        assertEquals(33, CompletionRate.percent(1.0 / 3))
        assertEquals(100, CompletionRate.percent(1.0))
        assertEquals(0, CompletionRate.percent(0.0))
    }
}
