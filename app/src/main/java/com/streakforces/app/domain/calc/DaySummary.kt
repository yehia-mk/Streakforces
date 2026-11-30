package com.streakforces.app.domain.calc

/** One Build habit as the day summary sees it. */
data class DayHabitState(val isEveryDay: Boolean, val isDone: Boolean)

/**
 * "X of Y done" for one day (SPEC.md): every-day habits always count; weekly and monthly
 * habits count only on days they're done, so they never block [allEveryDayDone].
 */
data class DaySummary(val done: Int, val total: Int, val allEveryDayDone: Boolean) {
    companion object {
        fun of(habits: List<DayHabitState>): DaySummary {
            val counted = habits.filter { it.isEveryDay || it.isDone }
            val everyDay = habits.filter { it.isEveryDay }
            return DaySummary(
                done = counted.count { it.isDone },
                total = counted.size,
                allEveryDayDone = everyDay.isNotEmpty() && everyDay.all { it.isDone },
            )
        }
    }
}
