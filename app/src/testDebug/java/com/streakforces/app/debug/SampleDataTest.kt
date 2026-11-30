package com.streakforces.app.debug

import com.streakforces.app.domain.calc.CleanTimeCalculator
import com.streakforces.app.domain.calc.Moment
import com.streakforces.app.domain.calc.StreakCalculator
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.Slip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** The debug-only sample data (lives in `src/testDebug` because the code is debug-only). */
class SampleDataTest {

    private val today = LocalDate.of(2026, 11, 28)
    private val zone = ZoneId.of("Africa/Cairo")

    private fun sample(firstDay: DayOfWeek = DayOfWeek.MONDAY, day: LocalDate = today) = SampleData.build(day, firstDay)

    @Test
    fun `the same day always gives the same sample`() {
        assertEquals(sample(), sample())
    }

    @Test
    fun `has every kind of habit`() {
        val habits = sample()
        assertEquals(7, habits.size)
        assertEquals(5, habits.count { it.type == HabitType.BUILD })
        assertEquals(2, habits.count { it.type == HabitType.QUIT })
        val periods = habits.flatMap { it.goals }.map { it.period }.toSet()
        assertEquals(setOf(GoalPeriod.DAY, GoalPeriod.WEEK, GoalPeriod.MONTH), periods)
        assertTrue("one habit has a goal change", habits.any { it.goals.size > 1 })
        assertEquals(habits.size, habits.map { it.name }.toSet().size)
    }

    @Test
    fun `nothing is checked off today or in the future, and goals are valid`() {
        for (firstDay in DayOfWeek.entries) {
            for (habit in sample(firstDay)) {
                assertTrue(habit.name, habit.completions.all { it < today })
                assertTrue(habit.name, habit.goals.all { it.times in Goal.timesRange(it.period) })
                assertEquals(habit.name, habit.goals.sortedBy { it.effectiveFrom }, habit.goals)
                if (habit.type == HabitType.BUILD) assertEquals(habit.createdOn, habit.goals.first().effectiveFrom)
            }
        }
    }

    @Test
    fun `meditate has a 12-day streak waiting for today`() {
        val meditate = sample().single { it.name == "Meditate" }
        val streak = StreakCalculator.streak(meditate.goals, meditate.completions, today, DayOfWeek.MONDAY)
        assertEquals(12, streak.current)
    }

    @Test
    fun `slips are after clean since and before now`() {
        val now = today.atTime(12, 0).atZone(zone)
        for (habit in sample().filter { it.type == HabitType.QUIT }) {
            val start = habit.cleanSince!!.atZone(zone).toInstant()
            habit.slips.forEach { (at, _) ->
                val instant = at.atZone(zone).toInstant()
                assertTrue(habit.name, instant > start && instant < now.toInstant())
            }
        }
        val soda = sample().single { it.name == "Soda" }
        val slips = soda.slips.mapIndexed { i, (at, note) -> Slip(i.toLong(), at.atZone(zone).toInstant(), zone, note) }
        val start = Moment(soda.cleanSince!!.atZone(zone).toInstant(), zone)
        assertEquals(18, CleanTimeCalculator.current(start, slips, now).days)
        assertEquals(23, CleanTimeCalculator.bestDays(start, slips, now))
    }

    @Test
    fun `works on the 1st of the month and on a leap day`() {
        for (day in listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 1))) {
            val habits = sample(day = day)
            assertTrue(habits.all { habit -> habit.completions.all { it < day } })
            assertTrue(habits.single { it.name == "Call family" }.completions.isNotEmpty())
        }
    }
}
