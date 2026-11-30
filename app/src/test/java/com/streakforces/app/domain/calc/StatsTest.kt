package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class StatsTest {

    // Saturday, Nov 28, 2026. Monday-first weeks: this week is Nov 23–29.
    private val today = LocalDate.of(2026, 11, 28)
    private val monday = DayOfWeek.MONDAY

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)
    private fun days(from: LocalDate, to: LocalDate): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toSet()

    private var nextId = 1L
    private fun build(goals: List<Goal>, done: Set<LocalDate> = emptySet(), id: Long = nextId++) = HabitWithHistory(
        habit = Habit(
            id = id, type = HabitType.BUILD, name = "Habit $id", emoji = null, colorKey = "teal", sortOrder = id.toInt(),
            createdAt = Instant.EPOCH, archivedAt = null, cleanSince = null, cleanSinceZone = null,
        ),
        goals = goals,
        completions = done,
    )

    private fun everyDay(from: LocalDate, done: Set<LocalDate> = emptySet()) = build(listOf(Goal.everyDay(from)), done)

    private fun week(habits: List<HabitWithHistory>, date: LocalDate = today) = SoFarRate.of(habits, GoalPeriod.WEEK, date, monday)
    private fun month(habits: List<HabitWithHistory>, date: LocalDate = today) = SoFarRate.of(habits, GoalPeriod.MONTH, date, monday)

    // ---- This week / this month so far ----------------------------------------------------------

    @Test
    fun `every-day habit counts the days so far, today only once it's done`() {
        val habit = everyDay(d(1, 1), days(d(11, 23), d(11, 26))) // Mon–Thu done, Fri missed
        assertEquals(4.0 / 5, week(listOf(habit))!!, 1e-9)

        val doneToday = everyDay(d(1, 1), days(d(11, 23), d(11, 26)) + today)
        assertEquals(5.0 / 6, week(listOf(doneToday))!!, 1e-9)
    }

    @Test
    fun `nothing to judge on the first day of the week until something is done`() {
        val mondayToday = d(11, 23)
        assertNull(week(listOf(everyDay(d(1, 1))), mondayToday))
        assertEquals(1.0, week(listOf(everyDay(d(1, 1), setOf(mondayToday))), mondayToday)!!, 1e-9)
    }

    @Test
    fun `a weekly goal is prorated, so early in the week one check-in is enough`() {
        val habit = build(listOf(Goal(d(1, 1), GoalPeriod.WEEK, 3)), setOf(d(11, 23)))
        // Tuesday: Monday asked for 3/7 of a day; 1 done → 100%.
        assertEquals(1.0, week(listOf(habit), d(11, 24))!!, 1e-9)
        // Thursday: Mon–Wed asked for 9/7; 1 done → 7/9.
        assertEquals(7.0 / 9, week(listOf(habit), d(11, 26))!!, 1e-9)
        // Sunday, with 3 done by Saturday: Mon–Sat asked for 18/7, 3 done → 100% (capped).
        val three = build(listOf(Goal(d(1, 1), GoalPeriod.WEEK, 3)), setOf(d(11, 23), d(11, 25), d(11, 27)))
        assertEquals(1.0, week(listOf(three), d(11, 29))!!, 1e-9)
    }

    @Test
    fun `a monthly goal is prorated by the month's length`() {
        val habit = build(listOf(Goal(d(1, 1), GoalPeriod.MONTH, 4)), setOf(d(11, 3), d(11, 17)))
        // Nov 1–27 asked for 27 × 4/30 = 3.6; 2 done.
        assertEquals(2 / 3.6, month(listOf(habit))!!, 1e-9)
    }

    @Test
    fun `a leap February has 29 shares`() {
        val habit = build(listOf(Goal(LocalDate.of(2028, 1, 1), GoalPeriod.MONTH, 4)), setOf(LocalDate.of(2028, 2, 3)))
        // Feb 1–14 asked for 14 × 4/29.
        assertEquals(29.0 / 56, month(listOf(habit), LocalDate.of(2028, 2, 15))!!, 1e-9)
        assertEquals(4.0 / 29, SoFarRate.dailyShare(Goal(LocalDate.of(2028, 1, 1), GoalPeriod.MONTH, 4), LocalDate.of(2028, 2, 29)), 1e-12)
        assertEquals(4.0 / 28, SoFarRate.dailyShare(Goal(LocalDate.of(2027, 1, 1), GoalPeriod.MONTH, 4), LocalDate.of(2027, 2, 1)), 1e-12)
    }

    @Test
    fun `a habit created mid-week counts from its first day`() {
        val habit = everyDay(d(11, 25), setOf(d(11, 25), d(11, 26)))
        assertEquals(2.0 / 3, week(listOf(habit))!!, 1e-9) // Wed–Fri asked, Wed + Thu done
    }

    @Test
    fun `a goal change mid-week applies day by day`() {
        // 2 a week until Wednesday, every day from Thursday Nov 26. Only Thursday done.
        val habit = build(listOf(Goal(d(1, 1), GoalPeriod.WEEK, 2), Goal.everyDay(d(11, 26))), setOf(d(11, 26)))
        // Asked: Mon–Wed 3 × 2/7 + Thu, Fri 2 × 1 = 20/7.
        assertEquals(7.0 / 20, week(listOf(habit))!!, 1e-9)
    }

    @Test
    fun `a habit done more than needed can't hide one that's behind`() {
        val ahead = build(listOf(Goal(d(1, 1), GoalPeriod.WEEK, 1)), days(d(11, 23), d(11, 27)))
        val behind = everyDay(d(1, 1))
        // Asked: 5/7 + 5. Done (capped): 5/7 + 0.
        assertEquals((5.0 / 7) / (5 + 5.0 / 7), week(listOf(ahead, behind))!!, 1e-9)
    }

    @Test
    fun `several habits are weighed by what their goals ask for`() {
        val daily = everyDay(d(1, 1), days(d(11, 23), d(11, 27)))
        val weekly = build(listOf(Goal(d(1, 1), GoalPeriod.WEEK, 1)))
        assertEquals(5 / (5 + 5.0 / 7), week(listOf(daily, weekly))!!, 1e-9)
    }

    @Test
    fun `the week can span two months while the month starts fresh`() {
        val tuesday = d(12, 1) // week Mon Nov 30 – Sun Dec 6
        val habit = everyDay(d(1, 1), setOf(d(11, 30)))
        assertEquals(1.0, week(listOf(habit), tuesday)!!, 1e-9)
        assertNull(month(listOf(habit), tuesday)) // Dec 1, not done yet
    }

    @Test
    fun `the year's first week takes days from the old year`() {
        val friday = d(1, 1, 2027) // week Mon Dec 28 – Sun Jan 3
        val habit = everyDay(d(1, 1), setOf(d(12, 28), d(12, 29), d(12, 30)))
        assertEquals(3.0 / 4, week(listOf(habit), friday)!!, 1e-9)
    }

    @Test
    fun `quit habits and no habits give nothing to judge`() {
        val quit = HabitWithHistory(
            habit = Habit(99, HabitType.QUIT, "Soda", null, "red", 0, Instant.EPOCH, null, Instant.EPOCH, "UTC"),
        )
        assertNull(week(listOf(quit)))
        assertNull(month(emptyList()))
    }

    // ---- Heatmap -----------------------------------------------------------------------------

    @Test
    fun `heatmap has 13 weeks ending this week, with future days blank`() {
        val heatmap = HeatmapCalculator.of(listOf(everyDay(d(1, 1))), today, monday)
        assertEquals(13, heatmap.weeks.size)
        assertEquals(d(8, 31), heatmap.weeks.first().start)
        assertEquals(d(11, 23), heatmap.weeks.last().start)
        assertTrue(heatmap.weeks.all { it.days.size == 7 })
        val last = heatmap.weeks.last().days
        assertEquals(today, last[5]!!.date)
        assertTrue(last[5]!!.isToday)
        assertNull(last[6]) // Sunday Nov 29
        assertEquals(13 * 7 - 1, heatmap.weeks.sumOf { w -> w.days.count { it != null } })
    }

    @Test
    fun `heatmap rows follow the first day of the week`() {
        val heatmap = HeatmapCalculator.of(listOf(everyDay(d(1, 1))), today, DayOfWeek.SUNDAY)
        assertEquals(d(11, 22), heatmap.weeks.last().start)
        assertEquals(DayOfWeek.SUNDAY, heatmap.weeks.first().start.dayOfWeek)
        assertTrue(heatmap.weeks.last().days.all { it != null }) // Sun Nov 22 – Sat Nov 28
    }

    @Test
    fun `each square is that day's X of Y done, like Today`() {
        val readDaily = everyDay(d(1, 1), setOf(d(11, 20), d(11, 21)))
        val gymDaily = everyDay(d(1, 1), setOf(d(11, 20)))
        val runWeekly = build(listOf(Goal(d(1, 1), GoalPeriod.WEEK, 3)), setOf(d(11, 20)))
        val heatmap = HeatmapCalculator.of(listOf(readDaily, gymDaily, runWeekly), today, monday)
        val byDate = heatmap.weeks.flatMap { it.days }.filterNotNull().associateBy { it.date }

        // Nov 20: all three done (the weekly one counts because it was done).
        assertEquals(3 to 3, byDate.getValue(d(11, 20)).let { it.done to it.total })
        assertEquals(4, byDate.getValue(d(11, 20)).level)
        // Nov 21: 1 of the 2 every-day habits; the weekly one doesn't count.
        assertEquals(1 to 2, byDate.getValue(d(11, 21)).let { it.done to it.total })
        assertEquals(2, byDate.getValue(d(11, 21)).level)
        // Nov 22: nothing done.
        assertEquals(0 to 2, byDate.getValue(d(11, 22)).let { it.done to it.total })
        assertEquals(0, byDate.getValue(d(11, 22)).level)
    }

    @Test
    fun `habits count only from the start of their history`() {
        val old = everyDay(d(1, 1), setOf(d(11, 10)))
        val newer = everyDay(d(11, 15), setOf(d(11, 12))) // checked off a day before it was created
        val heatmap = HeatmapCalculator.of(listOf(old, newer), today, monday)
        val byDate = heatmap.weeks.flatMap { it.days }.filterNotNull().associateBy { it.date }
        assertEquals(1, byDate.getValue(d(11, 10)).total)
        assertEquals(2, byDate.getValue(d(11, 12)).total)
        assertEquals(1, byDate.getValue(d(11, 12)).done)
    }

    @Test
    fun `days before any habit existed have nothing to count`() {
        val heatmap = HeatmapCalculator.of(listOf(everyDay(d(11, 1))), today, monday)
        val first = heatmap.weeks.first().days.first()!!
        assertEquals(0, first.total)
        assertEquals(0, first.level)
    }

    @Test
    fun `quit habits don't count in the heatmap`() {
        val quit = HabitWithHistory(
            habit = Habit(99, HabitType.QUIT, "Soda", null, "red", 0, Instant.EPOCH, null, Instant.EPOCH, "UTC"),
        )
        val heatmap = HeatmapCalculator.of(listOf(quit), today, monday)
        assertTrue(heatmap.weeks.flatMap { it.days }.filterNotNull().all { it.total == 0 })
    }

    @Test
    fun `levels split the share done into four steps`() {
        assertEquals(0, HeatmapCalculator.level(0, 5))
        assertEquals(0, HeatmapCalculator.level(0, 0))
        assertEquals(1, HeatmapCalculator.level(1, 7))
        assertEquals(1, HeatmapCalculator.level(1, 4))
        assertEquals(2, HeatmapCalculator.level(2, 7))
        assertEquals(2, HeatmapCalculator.level(2, 4))
        assertEquals(3, HeatmapCalculator.level(3, 4))
        assertEquals(3, HeatmapCalculator.level(5, 7))
        assertEquals(4, HeatmapCalculator.level(6, 7))
        assertEquals(4, HeatmapCalculator.level(7, 7))
        assertEquals(4, HeatmapCalculator.level(1, 1))
    }

    // ---- Ranking -----------------------------------------------------------------------------

    // Every-day habits created Thursday Nov 19 (a free pass); Nov 20–27 are judged.
    private val created = d(11, 19)

    @Test
    fun `strongest last-30-days rate first, nothing-to-judge-yet last`() {
        val half = everyDay(created, days(d(11, 20), d(11, 23))) // 4 of 8
        val perfect = everyDay(created, days(d(11, 20), d(11, 27))) // 8 of 8
        val brandNew = everyDay(today) // nothing to judge
        val mostly = everyDay(created, days(d(11, 20), d(11, 27)) - d(11, 24)) // 7 of 8
        val ranked = Ranking.rank(listOf(half, perfect, brandNew, mostly), today, monday)
        assertEquals(listOf(perfect, mostly, half, brandNew).map { it.habit.id }, ranked.map { it.item.habit.id })
        assertEquals(1.0, ranked[0].rate!!, 1e-9)
        assertNull(ranked[3].rate)
    }

    @Test
    fun `ties go to the longer current streak`() {
        val brokeEarly = everyDay(created, days(d(11, 21), d(11, 27))) // 7 of 8, streak 7
        val brokeLate = everyDay(created, days(d(11, 20), d(11, 27)) - d(11, 24)) // 7 of 8, streak 3
        val ranked = Ranking.rank(listOf(brokeLate, brokeEarly), today, monday)
        assertEquals(listOf(brokeEarly, brokeLate).map { it.habit.id }, ranked.map { it.item.habit.id })
        assertEquals(7, ranked[0].streak.current)
    }

    @Test
    fun `streaks in weeks compare with streaks in days`() {
        val daily = everyDay(created, days(d(11, 20), d(11, 27))) // 100%, 8 days
        // Once a week since Monday Nov 2: 3 weeks met → 100%, 3 weeks (about 21 days).
        val weekly = build(listOf(Goal(d(11, 2), GoalPeriod.WEEK, 1)), setOf(d(11, 3), d(11, 10), d(11, 17)))
        val ranked = Ranking.rank(listOf(daily, weekly), today, monday)
        assertEquals(listOf(weekly, daily).map { it.habit.id }, ranked.map { it.item.habit.id })
        assertEquals(21, Ranking.streakInDays(ranked[0].streak))
        assertEquals(30, Ranking.streakInDays(Streak(1, 1, GoalPeriod.MONTH)))
    }

    @Test
    fun `full ties keep the order on Today`() {
        val first = everyDay(created, days(d(11, 20), d(11, 27)))
        val second = everyDay(created, days(d(11, 20), d(11, 27)))
        val ranked = Ranking.rank(listOf(second, first), today, monday)
        assertEquals(listOf(first.habit.id, second.habit.id), ranked.map { it.item.habit.id })
    }

    @Test
    fun `quit habits aren't ranked`() {
        val quit = HabitWithHistory(
            habit = Habit(99, HabitType.QUIT, "Soda", null, "red", 0, Instant.EPOCH, null, Instant.EPOCH, "UTC"),
        )
        assertTrue(Ranking.rank(listOf(quit), today, monday).isEmpty())
    }
}
