package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.GoalPeriod.DAY
import com.streakforces.app.domain.model.GoalPeriod.MONTH
import com.streakforces.app.domain.model.GoalPeriod.WEEK
import com.streakforces.app.domain.time.DateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate

/**
 * Calendar used below: 2026-11-28 is a Saturday, so Monday-first weeks are
 * Nov 2–8, 9–15, 16–22, 23–29, Nov 30–Dec 6, Dec 7–13, ...
 */
class StreakCalculatorTest {

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

    private fun goal(from: LocalDate, period: GoalPeriod = DAY, times: Int = 1) = Goal(from, period, times)

    /** Every date from [from] to [to], both included. */
    private fun days(from: LocalDate, to: LocalDate): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toSet()

    private fun streak(
        goals: List<Goal>,
        done: Set<LocalDate>,
        today: LocalDate,
        firstDay: DayOfWeek = MONDAY,
    ) = StreakCalculator.streak(goals, done, today, firstDay)

    // ---- Every-day habits -------------------------------------------------------------------

    @Test
    fun `new habit with nothing done has no streak`() {
        assertEquals(Streak(0, 0, DAY), streak(listOf(goal(d(11, 28))), emptySet(), today = d(11, 28)))
    }

    @Test
    fun `checking off today starts a 1-day streak`() {
        assertEquals(Streak(1, 1, DAY), streak(listOf(goal(d(11, 28))), setOf(d(11, 28)), today = d(11, 28)))
    }

    @Test
    fun `today is never missed until midnight`() {
        // Done yesterday, not yet today: the streak is still 2, not broken.
        val goals = listOf(goal(d(11, 26)))
        assertEquals(2, streak(goals, setOf(d(11, 26), d(11, 27)), today = d(11, 28)).current)
    }

    @Test
    fun `a missed day ends the streak but best remembers it`() {
        val goals = listOf(goal(d(11, 20)))
        val done = days(d(11, 20), d(11, 24)) + setOf(d(11, 26), d(11, 27), d(11, 28))
        assertEquals(Streak(current = 3, best = 5, unit = DAY), streak(goals, done, today = d(11, 28)))
    }

    @Test
    fun `nothing done after a miss means zero`() {
        val goals = listOf(goal(d(11, 20)))
        assertEquals(Streak(0, 3, DAY), streak(goals, days(d(11, 20), d(11, 22)), today = d(11, 28)))
    }

    @Test
    fun `checking off a day before the habit was created still counts`() {
        // Owner's M2 check: add Read today, check it, go back to yesterday and check it -> 2 days.
        val goals = listOf(goal(d(11, 28)))
        assertEquals(Streak(2, 2, DAY), streak(goals, setOf(d(11, 27), d(11, 28)), today = d(11, 28)))
    }

    @Test
    fun `gaps before the creation date still break the streak`() {
        val goals = listOf(goal(d(11, 28)))
        assertEquals(1, streak(goals, setOf(d(11, 25), d(11, 28)), today = d(11, 28)).current)
    }

    @Test
    fun `the creation day is a free pass`() {
        // Created late on the 27th without checking it off: the 27th doesn't break anything.
        val goals = listOf(goal(d(11, 27)))
        assertEquals(1, streak(goals, setOf(d(11, 28)), today = d(11, 28)).current)
        // But the day after creation does count as missed.
        assertEquals(1, streak(listOf(goal(d(11, 26))), setOf(d(11, 28)), today = d(11, 28)).current)
        assertEquals(Streak(0, 0, DAY), streak(listOf(goal(d(11, 26))), emptySet(), today = d(11, 28)))
    }

    @Test
    fun `streak runs across month and year ends`() {
        val goals = listOf(goal(d(12, 20)))
        val done = days(d(12, 30), d(1, 2, 2027))
        assertEquals(4, streak(goals, done, today = d(1, 2, 2027)).current)
    }

    @Test
    fun `leap day is a day like any other`() {
        val goals = listOf(goal(d(2, 1, 2028)))
        assertEquals(3, streak(goals, days(d(2, 28, 2028), d(3, 1, 2028)), today = d(3, 1, 2028)).current)
        // Without Feb 29, the streak breaks in a leap year...
        assertEquals(1, streak(goals, setOf(d(2, 28, 2028), d(3, 1, 2028)), today = d(3, 1, 2028)).current)
        // ...but Feb 28 -> Mar 1 is unbroken in a normal year.
        val goals2027 = listOf(goal(d(2, 1, 2027)))
        assertEquals(2, streak(goals2027, setOf(d(2, 28, 2027), d(3, 1, 2027)), today = d(3, 1, 2027)).current)
    }

    @Test
    fun `daylight saving change days count once`() {
        // US clocks fell back on 2026-11-01; check-ins are plain dates, so nothing shifts.
        val goals = listOf(goal(d(10, 30)))
        assertEquals(3, streak(goals, days(d(10, 31), d(11, 2)), today = d(11, 2)).current)
    }

    @Test
    fun `time zone change that moves today back a day keeps the streak`() {
        // Checked off on the 27th and 28th, then flew west: the phone now says it's the 27th.
        val goals = listOf(goal(d(11, 20)))
        assertEquals(2, streak(goals, setOf(d(11, 27), d(11, 28)), today = d(11, 27)).current)
        // A habit created "tomorrow" (same flight) shows no streak and doesn't crash.
        assertEquals(Streak(0, 0, DAY), streak(listOf(goal(d(11, 28))), emptySet(), today = d(11, 27)))
    }

    // ---- Weekly goals -----------------------------------------------------------------------

    private val threeAWeek = listOf(goal(d(11, 2), WEEK, 3)) // created Monday Nov 2

    @Test
    fun `week in progress counts only once its goal is reached`() {
        val done = setOf(d(11, 2), d(11, 3))
        assertEquals(Streak(0, 0, WEEK), streak(threeAWeek, done, today = d(11, 5)))
        assertEquals(Streak(1, 1, WEEK), streak(threeAWeek, done + d(11, 5), today = d(11, 5)))
    }

    @Test
    fun `weeks in a row that met the goal`() {
        val done = setOf(
            d(11, 2), d(11, 4), d(11, 6), // week 1: 3
            d(11, 9), d(11, 10), d(11, 11), d(11, 12), // week 2: 4 (more is fine)
            d(11, 20), d(11, 21), d(11, 22), // week 3: 3, all at the end of the week
        )
        // Week 4 (Nov 23-29) has nothing yet, but it's still running on the 28th.
        assertEquals(Streak(3, 3, WEEK), streak(threeAWeek, done, today = d(11, 28)))
        // Once week 4 is over without 3 days, the streak is gone.
        assertEquals(Streak(0, 3, WEEK), streak(threeAWeek, done, today = d(11, 30)))
    }

    @Test
    fun `a missed week ends the weekly streak`() {
        val done = setOf(
            d(11, 2), d(11, 3), d(11, 4),
            d(11, 9), d(11, 10), d(11, 11),
            d(11, 16), d(11, 17), // week 3: only 2 -> missed
            d(11, 23), d(11, 24), d(11, 25),
        )
        assertEquals(Streak(1, 2, WEEK), streak(threeAWeek, done, today = d(11, 28)))
    }

    @Test
    fun `the week a habit is created in is a free pass`() {
        // Created Wednesday Nov 25 with 3 a week; only 1 done that week.
        val goals = listOf(goal(d(11, 25), WEEK, 3))
        val done = setOf(d(11, 27), d(11, 30), d(12, 1), d(12, 2))
        assertEquals(Streak(1, 1, WEEK), streak(goals, done, today = d(12, 8)))
        // ...and it counts if the goal is reached anyway.
        val full = done + setOf(d(11, 28), d(11, 29))
        assertEquals(Streak(2, 2, WEEK), streak(goals, full, today = d(12, 8)))
    }

    @Test
    fun `the first day of the week changes how weeks are grouped`() {
        // Created Monday Nov 16, 3 a week; done Sat Nov 28, Sun Nov 29 and Mon Nov 30. Today: Thu Dec 3.
        val goals = listOf(goal(d(11, 16), WEEK, 3))
        val done = setOf(d(11, 28), d(11, 29), d(11, 30))
        val today = d(12, 3)

        // Saturday-first: all three fall in the week Sat Nov 28 - Fri Dec 4 -> goal met.
        assertEquals(1, streak(goals, done, today, SATURDAY).current)
        assertEquals(3, StreakCalculator.progressOn(goals, done, today, SATURDAY)!!.done)

        // Sunday-first: Sat Nov 28 belongs to the previous week; this week has 2 of 3 so far.
        assertEquals(0, streak(goals, done, today, SUNDAY).current)
        assertEquals(2, StreakCalculator.progressOn(goals, done, today, SUNDAY)!!.done)

        // Monday-first: only Mon Nov 30 is in this week.
        assertEquals(0, streak(goals, done, today, MONDAY).current)
        assertEquals(1, StreakCalculator.progressOn(goals, done, today, MONDAY)!!.done)
    }

    @Test
    fun `weekly streak crosses the year end`() {
        // Monday-first weeks: Dec 21-27, Dec 28 2026 - Jan 3 2027, Jan 4-10.
        val goals = listOf(goal(d(12, 21), WEEK, 2))
        val done = setOf(d(12, 22), d(12, 23), d(12, 31), d(1, 1, 2027), d(1, 5, 2027), d(1, 6, 2027))
        assertEquals(3, streak(goals, done, today = d(1, 7, 2027)).current)
    }

    // ---- Monthly goals ----------------------------------------------------------------------

    @Test
    fun `monthly streak across the year end, with a free first month`() {
        val goals = listOf(goal(d(11, 10), MONTH, 10))
        val november = setOf(d(11, 12), d(11, 20)) // creation month: only 2, free pass
        val december = days(d(12, 1), d(12, 10)) // 10 -> met
        val january = days(d(1, 1, 2027), d(1, 3, 2027)) // 3 so far, month still running
        assertEquals(Streak(1, 1, MONTH), streak(goals, november + december + january, today = d(1, 15, 2027)))
        // Missing December's goal breaks it.
        val shortDecember = days(d(12, 1), d(12, 9))
        assertEquals(Streak(0, 0, MONTH), streak(goals, november + shortDecember + january, today = d(1, 15, 2027)))
    }

    @Test
    fun `28 a month needs every day of a normal February but not a leap one`() {
        val goals = listOf(goal(d(1, 1, 2027), MONTH, 28))
        val january = days(d(1, 1, 2027), d(1, 28, 2027))
        // 27 of 28 days in February 2027: missed (March has just started, so the streak is 0).
        assertEquals(Streak(0, 1, MONTH), streak(goals, january + days(d(2, 1, 2027), d(2, 27, 2027)), today = d(3, 1, 2027)))
        assertEquals(Streak(2, 2, MONTH), streak(goals, january + days(d(2, 1, 2027), d(2, 28, 2027)), today = d(3, 1, 2027)))

        val goals2028 = listOf(goal(d(1, 1, 2028), MONTH, 28))
        val jan2028 = days(d(1, 1, 2028), d(1, 28, 2028))
        // Feb 2028 has 29 days; 28 of them (skipping the leap day) is enough.
        val feb2028 = days(d(2, 1, 2028), d(2, 28, 2028))
        assertEquals(2, streak(goals2028, jan2028 + feb2028, today = d(3, 1, 2028)).current)
    }

    // ---- Goal changes -----------------------------------------------------------------------

    @Test
    fun `raising the weekly goal keeps the streak and leaves past weeks alone`() {
        // 3 a week from Nov 2; 4 a week from Monday Nov 30.
        val goals = listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 30), WEEK, 4))
        val novemberWeeks = setOf(
            d(11, 2), d(11, 3), d(11, 4),
            d(11, 9), d(11, 10), d(11, 11),
            d(11, 16), d(11, 17), d(11, 18),
            d(11, 23), d(11, 24), d(11, 25),
        )
        val fourInWeek5 = setOf(d(11, 30), d(12, 1), d(12, 2), d(12, 3))
        assertEquals(Streak(5, 5, WEEK), streak(goals, novemberWeeks + fourInWeek5, today = d(12, 8)))

        // Only 3 in the first 4-a-week week: that week is missed, the November weeks still count as best.
        val threeInWeek5 = setOf(d(11, 30), d(12, 1), d(12, 2))
        assertEquals(Streak(0, 4, WEEK), streak(goals, novemberWeeks + threeInWeek5, today = d(12, 8)))

        val periods = StreakCalculator.periods(goals, novemberWeeks + threeInWeek5, d(12, 8), MONDAY)
        assertEquals(List(4) { 3 } + listOf(4, 4), periods.map { it.goal.times })
        assertEquals(
            List(4) { PeriodStatus.MET } + listOf(PeriodStatus.MISSED, PeriodStatus.PENDING),
            periods.map { it.status },
        )
    }

    @Test
    fun `switching from every day to weekly starts a new streak in weeks`() {
        val goals = listOf(goal(d(11, 2), DAY), goal(d(11, 30), WEEK, 3))
        val daily = days(d(11, 2), d(11, 29)) // 28 days in a row
        assertEquals(Streak(0, 0, WEEK), streak(goals, daily + d(11, 30), today = d(12, 2)))
        val week = setOf(d(11, 30), d(12, 2), d(12, 4))
        assertEquals(Streak(1, 1, WEEK), streak(goals, daily + week, today = d(12, 7)))
        // Before the switch, the habit had a 28-day streak.
        assertEquals(Streak(28, 28, DAY), streak(goals, daily, today = d(11, 29)))
    }

    @Test
    fun `a period cut short by a goal change is a free pass`() {
        // The new goal starts on a Wednesday (e.g. the first day of the week was changed in between),
        // so the week Nov 23-29 is split into two short pieces; neither can break the streak.
        val goals = listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 25), WEEK, 2))
        val done = setOf(
            d(11, 2), d(11, 3), d(11, 4),
            d(11, 9), d(11, 10), d(11, 11),
            d(11, 16), d(11, 17), d(11, 18),
            d(11, 23), // the short piece Nov 23-24: 1 of 3
            // the short piece Nov 25-29: nothing
            d(11, 30), d(12, 1), // week Nov 30 - Dec 6: 2 of 2
        )
        val periods = StreakCalculator.periods(goals, done, d(12, 8), MONDAY)
        val cut = periods.filter { it.isPartial }
        assertEquals(listOf(d(11, 23), d(11, 25)), cut.map { it.range.start })
        assertEquals(listOf(PeriodStatus.FREE, PeriodStatus.FREE), cut.map { it.status })
        assertEquals(4, streak(goals, done, today = d(12, 8)).current)
    }

    @Test
    fun `progress uses the goal in effect on that date`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 30), MONTH, 12))
        val done = setOf(d(11, 24), d(11, 26), d(12, 1))
        val november = StreakCalculator.progressOn(goals, done, d(11, 26), MONDAY)!!
        assertEquals(PeriodProgress(DateRange(d(11, 23), d(11, 29)), WEEK, 2, 3), november)
        val december = StreakCalculator.progressOn(goals, done, d(12, 3), MONDAY)!!
        assertEquals(MONTH, december.period)
        assertEquals(1, december.done)
        assertEquals(12, december.target)
    }

    @Test
    fun `no goals means no streak and no progress`() {
        assertEquals(Streak.NONE, streak(emptyList(), setOf(d(11, 28)), today = d(11, 28)))
        assertNull(StreakCalculator.progressOn(emptyList(), emptySet(), d(11, 28), MONDAY))
    }

    @Test
    fun `years of daily data are handled`() {
        val goals = listOf(goal(d(1, 1, 2020)))
        val done = days(d(1, 1, 2020), d(11, 28))
        val result = streak(goals, done, today = d(11, 28))
        assertEquals(done.size, result.current)
        assertEquals(done.size, result.best)
    }
}
