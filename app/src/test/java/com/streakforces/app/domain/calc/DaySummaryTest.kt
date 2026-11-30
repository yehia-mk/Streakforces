package com.streakforces.app.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Test

class DaySummaryTest {

    private val dailyDone = DayHabitState(isEveryDay = true, isDone = true)
    private val dailyOpen = DayHabitState(isEveryDay = true, isDone = false)
    private val weeklyDone = DayHabitState(isEveryDay = false, isDone = true)
    private val weeklyOpen = DayHabitState(isEveryDay = false, isDone = false)

    @Test
    fun `counts every-day habits`() {
        assertEquals(DaySummary(1, 2, allEveryDayDone = false), DaySummary.of(listOf(dailyDone, dailyOpen)))
        assertEquals(DaySummary(2, 2, allEveryDayDone = true), DaySummary.of(listOf(dailyDone, dailyDone)))
    }

    @Test
    fun `weekly habits count only on days they are done`() {
        assertEquals(DaySummary(1, 2, allEveryDayDone = false), DaySummary.of(listOf(dailyOpen, weeklyDone, weeklyOpen)))
        assertEquals(DaySummary(2, 2, allEveryDayDone = true), DaySummary.of(listOf(dailyDone, weeklyDone, weeklyOpen)))
    }

    @Test
    fun `weekly habits never block the celebration`() {
        assertEquals(DaySummary(1, 1, allEveryDayDone = true), DaySummary.of(listOf(dailyDone, weeklyOpen)))
    }

    @Test
    fun `no every-day habits means nothing to celebrate`() {
        assertEquals(DaySummary(1, 1, allEveryDayDone = false), DaySummary.of(listOf(weeklyDone)))
        assertEquals(DaySummary(0, 0, allEveryDayDone = false), DaySummary.of(emptyList()))
    }
}
