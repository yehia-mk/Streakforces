package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Slip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ChartsTest {

    // Saturday, Nov 28, 2026. Monday-first weeks: this week is Nov 23–29.
    private val today = LocalDate.of(2026, 11, 28)
    private val monday = DayOfWeek.MONDAY

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)
    private fun days(from: LocalDate, to: LocalDate): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toSet()

    // ---- Weekly chart -----------------------------------------------------------------------

    @Test
    fun `shows 12 weeks ending with the week that contains today`() {
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(1, 1))), emptySet(), today, monday)
        assertEquals(12, bars.size)
        assertEquals(d(9, 7), bars.first().weekStart)
        assertEquals(d(11, 23), bars.last().weekStart)
        assertTrue(bars.last().isCurrent)
        assertEquals(1, bars.count { it.isCurrent })
        bars.zipWithNext().forEach { (a, b) -> assertEquals(a.weekStart.plusWeeks(1), b.weekStart) }
    }

    @Test
    fun `each bar counts the days done in its week`() {
        val done = days(d(11, 20), d(11, 27)) + d(10, 1)
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(10, 1))), done, today, monday)
        assertEquals(3, bars.single { it.weekStart == d(11, 16) }.done) // Nov 20, 21, 22
        assertEquals(5, bars.last().done) // Nov 23–27, today not done yet
        assertEquals(1, bars.single { it.weekStart == d(9, 28) }.done) // Oct 1
        assertEquals(0, bars.single { it.weekStart == d(11, 9) }.done)
    }

    @Test
    fun `weeks that ended before the habit existed are empty`() {
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(10, 1))), emptySet(), today, monday)
        // Sep 7, 14 and 21 end before Oct 1; the week of Sep 28 – Oct 4 contains it.
        assertEquals(listOf(true, true, true, false), bars.take(4).map { it.isBeforeStart })
        assertTrue(bars.drop(3).none { it.isBeforeStart })
    }

    @Test
    fun `a day checked off before the creation date starts the history earlier`() {
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(10, 1))), setOf(d(9, 10)), today, monday)
        assertFalse(bars.first().isBeforeStart)
        assertEquals(1, bars.first().done)
    }

    @Test
    fun `weekly goals draw a goal line that follows goal changes`() {
        val goals = listOf(Goal(d(10, 1), GoalPeriod.WEEK, 3), Goal(d(11, 16), GoalPeriod.WEEK, 4))
        val bars = WeeklyChart.lastWeeks(goals, emptySet(), today, monday)
        assertNull(bars.first().goal) // before the habit existed
        assertEquals(3, bars.single { it.weekStart == d(11, 9) }.goal)
        assertEquals(4, bars.single { it.weekStart == d(11, 16) }.goal)
        assertEquals(4, bars.last().goal)
    }

    @Test
    fun `every-day and monthly goals have no goal line`() {
        assertTrue(WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(1, 1))), emptySet(), today, monday).all { it.goal == null })
        assertTrue(WeeklyChart.lastWeeks(listOf(Goal(d(1, 1), GoalPeriod.MONTH, 4)), emptySet(), today, monday).all { it.goal == null })
    }

    @Test
    fun `a switch from weekly to every day mid-week uses the goal at the end of that week`() {
        // 2 a week, then every day from Thursday Nov 19.
        val goals = listOf(Goal(d(10, 1), GoalPeriod.WEEK, 2), Goal.everyDay(d(11, 19)))
        val bars = WeeklyChart.lastWeeks(goals, emptySet(), today, monday)
        assertEquals(2, bars.single { it.weekStart == d(11, 9) }.goal)
        assertNull(bars.single { it.weekStart == d(11, 16) }.goal)
    }

    @Test
    fun `weeks follow the chosen first day of the week`() {
        val done = setOf(d(11, 22), d(11, 23), d(11, 28))
        val goals = listOf(Goal.everyDay(d(1, 1)))

        val sunday = WeeklyChart.lastWeeks(goals, done, today, DayOfWeek.SUNDAY)
        assertEquals(d(11, 22), sunday.last().weekStart)
        assertEquals(3, sunday.last().done)

        // Saturday-first: today starts a new week, so only today is in it.
        val saturday = WeeklyChart.lastWeeks(goals, done, today, DayOfWeek.SATURDAY)
        assertEquals(d(11, 28), saturday.last().weekStart)
        assertEquals(1, saturday.last().done)
        assertEquals(2, saturday[10].done) // Nov 21–27

        val mondayBars = WeeklyChart.lastWeeks(goals, done, today, monday)
        assertEquals(2, mondayBars.last().done) // Nov 23 and 28
        assertEquals(1, mondayBars[10].done) // Nov 22
    }

    @Test
    fun `a week across the new year counts days from both years`() {
        val newYear = d(1, 2, 2027) // Saturday
        val done = setOf(d(12, 30), d(12, 31), d(1, 1, 2027), d(1, 2, 2027))
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(6, 1))), done, newYear, monday)
        assertEquals(d(12, 28), bars.last().weekStart)
        assertEquals(4, bars.last().done)
    }

    @Test
    fun `a week with a leap day counts it`() {
        val leap = LocalDate.of(2028, 3, 3) // Friday
        val done = setOf(LocalDate.of(2028, 2, 28), LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 1))
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(LocalDate.of(2028, 1, 1))), done, leap, monday)
        assertEquals(LocalDate.of(2028, 2, 28), bars.last().weekStart)
        assertEquals(3, bars.last().done)
    }

    @Test
    fun `no goals means no chart`() {
        assertTrue(WeeklyChart.lastWeeks(emptyList(), setOf(today), today, monday).isEmpty())
    }

    @Test
    fun `average counts only finished weeks since the habit started`() {
        val done = days(d(11, 2), d(11, 4)) + days(d(11, 9), d(11, 13)) + days(d(11, 23), d(11, 27))
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(11, 2))), done, today, monday)
        // Finished weeks since Nov 2: Nov 2 (3), Nov 9 (5), Nov 16 (0). The current week (5) doesn't count.
        assertEquals(8.0 / 3, WeeklyChart.averagePerWeek(bars)!!, 1e-9)
    }

    @Test
    fun `average is empty in the habit's first week`() {
        val bars = WeeklyChart.lastWeeks(listOf(Goal.everyDay(d(11, 25))), setOf(d(11, 25)), today, monday)
        assertNull(WeeklyChart.averagePerWeek(bars))
    }

    // ---- Clean streak chart -----------------------------------------------------------------

    private val cairo = ZoneId.of("Africa/Cairo")
    private fun moment(local: String, zone: ZoneId = cairo) = Moment(LocalDateTime.parse(local).atZone(zone).toInstant(), zone)
    private fun slip(id: Long, local: String) = moment(local).let { Slip(id, it.at, it.zone, null) }
    private val now: ZonedDateTime = LocalDateTime.parse("2026-11-28T18:00").atZone(cairo)

    @Test
    fun `one bar per clean streak, oldest first, the current one last`() {
        val start = moment("2026-11-01T09:00")
        val slips = listOf(slip(2, "2026-11-18T08:00"), slip(1, "2026-11-10T21:15"))
        val result = CleanStreakChart.bars(CleanTimeCalculator.stretches(start, slips, now))
        assertEquals(0, result.olderHidden)
        assertEquals(listOf(9L, 8L, 10L), result.bars.map { it.days })
        assertEquals(listOf(d(11, 1), d(11, 10), d(11, 18)), result.bars.map { it.start })
        assertEquals(listOf(d(11, 10), d(11, 18), null), result.bars.map { it.end })
        assertEquals(listOf(false, false, true), result.bars.map { it.isCurrent })
    }

    @Test
    fun `no slips is a single bar for the whole time`() {
        val result = CleanStreakChart.bars(CleanTimeCalculator.stretches(moment("2026-11-01T09:00"), emptyList(), now))
        assertEquals(1, result.bars.size)
        assertEquals(27L, result.bars.single().days)
        assertTrue(result.bars.single().isCurrent)
    }

    @Test
    fun `only the newest 12 streaks are shown`() {
        val start = moment("2026-08-01T09:00")
        // A slip every 5 days: Aug 6, Aug 11, ... Oct 10.
        val slips = (1..14).map { slip(it.toLong(), LocalDateTime.parse("2026-08-01T20:00").plusDays(it * 5L).toString()) }
        val result = CleanStreakChart.bars(CleanTimeCalculator.stretches(start, slips, now))
        assertEquals(12, result.bars.size)
        assertEquals(3, result.olderHidden) // 15 streaks in all
        assertTrue(result.bars.last().isCurrent)
        assertEquals(d(8, 16), result.bars.first().start) // the 3rd slip starts the oldest one shown
    }

    @Test
    fun `a slip right at the start makes a zero-day streak`() {
        val result = CleanStreakChart.bars(
            CleanTimeCalculator.stretches(moment("2026-11-27T09:00"), listOf(slip(1, "2026-11-27T22:00")), now),
        )
        assertEquals(listOf(0L, 1L), result.bars.map { it.days })
    }
}
