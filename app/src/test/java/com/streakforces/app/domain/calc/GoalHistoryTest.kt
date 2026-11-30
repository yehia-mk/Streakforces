package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.GoalPeriod.DAY
import com.streakforces.app.domain.model.GoalPeriod.MONTH
import com.streakforces.app.domain.model.GoalPeriod.WEEK
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate

/**
 * Calendar used below: 2026-11-28 is a Saturday, so Monday-first weeks are
 * Nov 2–8, 9–15, 16–22, 23–29, Nov 30–Dec 6, ... Nov 25 is a Wednesday.
 */
class GoalHistoryTest {

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

    private fun goal(from: LocalDate, period: GoalPeriod = DAY, times: Int = 1) = Goal(from, period, times)

    private fun days(vararg dates: LocalDate): Set<LocalDate> = dates.toSet()

    private fun change(
        goals: List<Goal>,
        period: GoalPeriod,
        times: Int,
        today: LocalDate,
        firstDay: DayOfWeek = MONDAY,
    ) = GoalHistory.change(goals, period, times, today, firstDay)

    /** Three check-ins in each of the Monday-first weeks Nov 2–8, 9–15 and 16–22. */
    private val threeWeeksOfThree = days(
        d(11, 2), d(11, 3), d(11, 4),
        d(11, 9), d(11, 10), d(11, 11),
        d(11, 16), d(11, 17), d(11, 18),
    )

    // ---- When a change starts -------------------------------------------------------------------

    @Test
    fun `the same goal changes nothing`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        assertEquals(goals, change(goals, WEEK, 3, today = d(11, 25)))
    }

    @Test
    fun `a weekly change starts at the beginning of this week`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        assertEquals(
            listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 23), WEEK, 4)),
            change(goals, WEEK, 4, today = d(11, 25)),
        )
    }

    @Test
    fun `the week start follows the chosen first day of the week`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        assertEquals(d(11, 22), change(goals, WEEK, 4, today = d(11, 25), firstDay = SUNDAY).last().effectiveFrom)
        assertEquals(d(11, 21), change(goals, WEEK, 4, today = d(11, 25), firstDay = SATURDAY).last().effectiveFrom)
    }

    @Test
    fun `an every-day goal changed to weekly starts today, so past days keep the old goal`() {
        val goals = listOf(goal(d(11, 2)))
        assertEquals(
            listOf(goal(d(11, 2)), goal(d(11, 25), WEEK, 3)),
            change(goals, WEEK, 3, today = d(11, 25)),
        )
    }

    @Test
    fun `a weekly goal changed to every day starts at the beginning of this week`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        assertEquals(
            listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 23))),
            change(goals, DAY, 1, today = d(11, 25)),
        )
    }

    @Test
    fun `a monthly goal changed to weekly starts on the 1st`() {
        val goals = listOf(goal(d(10, 5), MONTH, 10))
        assertEquals(
            listOf(goal(d(10, 5), MONTH, 10), goal(d(12, 1), WEEK, 2)),
            change(goals, WEEK, 2, today = d(12, 16)),
        )
    }

    @Test
    fun `weekly to monthly in a week that began last month starts in last month`() {
        // Tue Dec 1: this Monday-first week began on Mon Nov 30.
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        val changed = change(goals, MONTH, 10, today = d(12, 1))
        assertEquals(listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 30), MONTH, 10)), changed)

        // The one-day piece of November (Nov 30) can't break the new monthly streak.
        val periods = StreakCalculator.periods(changed, threeWeeksOfThree, d(12, 1), MONDAY)
        val novemberPiece = periods.single { it.goal.period == MONTH && it.range.start == d(11, 30) }
        assertEquals(d(11, 30), novemberPiece.range.endInclusive)
        assertEquals(PeriodStatus.FREE, novemberPiece.status)
    }

    @Test
    fun `a monthly change at the start of a year starts on Jan 1`() {
        val goals = listOf(goal(d(6, 1), MONTH, 10))
        assertEquals(d(1, 1, 2027), change(goals, MONTH, 12, today = d(1, 3, 2027)).last().effectiveFrom)
    }

    @Test
    fun `a weekly change on New Year's Day starts in the old year`() {
        // Fri Jan 1, 2027: the Monday-first week began on Mon Dec 28, 2026.
        val goals = listOf(goal(d(6, 1), WEEK, 3))
        assertEquals(d(12, 28, 2026), change(goals, WEEK, 4, today = d(1, 1, 2027)).last().effectiveFrom)
    }

    @Test
    fun `a monthly change on a leap day starts on Feb 1`() {
        val goals = listOf(goal(d(1, 10, 2028), MONTH, 10))
        assertEquals(d(2, 1, 2028), change(goals, MONTH, 20, today = d(2, 29, 2028)).last().effectiveFrom)
    }

    // ---- Replacing instead of adding ------------------------------------------------------------

    @Test
    fun `a change in the week the habit was created replaces the first goal and keeps its date`() {
        val goals = listOf(goal(d(11, 25), WEEK, 3)) // created on Wednesday
        assertEquals(listOf(goal(d(11, 25), WEEK, 5)), change(goals, WEEK, 5, today = d(11, 27)))
    }

    @Test
    fun `an every-day habit changed on the day it was created is simply replaced`() {
        val goals = listOf(goal(d(11, 28)))
        assertEquals(listOf(goal(d(11, 28), MONTH, 8)), change(goals, MONTH, 8, today = d(11, 28)))
    }

    @Test
    fun `a second change in the same week replaces the first one`() {
        val once = change(listOf(goal(d(11, 2), WEEK, 3)), WEEK, 4, today = d(11, 25))
        val twice = change(once, WEEK, 5, today = d(11, 26))
        assertEquals(listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 23), WEEK, 5)), twice)
    }

    @Test
    fun `changing back in the same week removes the change`() {
        val original = listOf(goal(d(11, 2), WEEK, 3))
        val changed = change(original, WEEK, 4, today = d(11, 25))
        assertEquals(original, change(changed, WEEK, 3, today = d(11, 27)))
    }

    @Test
    fun `after a time-zone change makes today earlier than the latest goal, that goal is replaced`() {
        // The last change started Mon Nov 23; flying west makes "today" Sun Nov 22 for a moment.
        val goals = listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 23), WEEK, 4))
        assertEquals(
            listOf(goal(d(11, 2), WEEK, 3), goal(d(11, 23), WEEK, 2)),
            change(goals, WEEK, 2, today = d(11, 22)),
        )
    }

    @Test
    fun `a habit with no goal yet gets one starting today`() {
        assertEquals(listOf(goal(d(11, 28), WEEK, 2)), change(emptyList(), WEEK, 2, today = d(11, 28)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `goals outside the allowed range are refused`() {
        change(listOf(goal(d(11, 2), WEEK, 3)), WEEK, 7, today = d(11, 25))
    }

    // ---- Streaks survive goal changes -----------------------------------------------------------

    @Test
    fun `raising a weekly goal keeps the streak earned under the old goal`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        val done = threeWeeksOfThree + d(11, 23)
        val before = StreakCalculator.streak(goals, done, d(11, 25), MONDAY)
        val after = StreakCalculator.streak(change(goals, WEEK, 5, today = d(11, 25)), done, d(11, 25), MONDAY)
        assertEquals(Streak(current = 3, best = 3, unit = WEEK), before)
        assertEquals(before, after)
    }

    @Test
    fun `past weeks are judged by the old goal even if they wouldn't meet the new one`() {
        // Weeks with 3 check-ins met "3 a week". Raising it to 5 doesn't turn them into misses.
        val changed = change(listOf(goal(d(11, 2), WEEK, 3)), WEEK, 5, today = d(11, 25))
        val periods = StreakCalculator.periods(changed, threeWeeksOfThree, d(11, 25), MONDAY)
        assertEquals(List(3) { PeriodStatus.MET }, periods.take(3).map { it.status })
        assertEquals(5, periods.last().goal.times)
        assertEquals(PeriodStatus.PENDING, periods.last().status)
    }

    @Test
    fun `lowering the goal counts this week as soon as it's reached`() {
        val goals = listOf(goal(d(11, 2), WEEK, 3))
        val done = threeWeeksOfThree + days(d(11, 23), d(11, 24))
        val changed = change(goals, WEEK, 2, today = d(11, 25))
        assertEquals(4, StreakCalculator.streak(changed, done, d(11, 25), MONDAY).current)
    }

    @Test
    fun `the week cut short by switching from every day to weekly can't break the new streak`() {
        // Every day since Nov 2, switched to 3 a week on Sat Nov 28; nothing done on Nov 28-29.
        val changed = change(listOf(goal(d(11, 2))), WEEK, 3, today = d(11, 28))
        val periods = StreakCalculator.periods(changed, emptySet(), d(11, 30), MONDAY)
        val cutShort = periods.single { it.goal.period == WEEK && it.range.start == d(11, 28) }
        assertEquals(d(11, 29), cutShort.range.endInclusive)
        assertEquals(PeriodStatus.FREE, cutShort.status)
        // The days before the change are still judged as every-day days.
        assertEquals(26, periods.count { it.goal.period == DAY })
    }
}
