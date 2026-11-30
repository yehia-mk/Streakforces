package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.time.calendarPeriod
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Goal changes (SPEC.md rule 1: "Changing a habit's goal applies from the current week/month
 * onward; past periods keep the old goal").
 *
 * - The new goal starts at the beginning of the period that the *current* goal is in today:
 *   today for an every-day goal, the start of this week for a weekly one, the 1st for a monthly
 *   one. Periods of the old goal that already ended are never touched.
 * - It never starts before the latest goal row. When it would start on (or before) that row's
 *   date, e.g. a second change in the same week or a change in the week the habit was created,
 *   that row is replaced instead of adding a new one, so the creation date stays the same.
 * - If the replaced row ends up equal to the goal before it, it's dropped, so the earlier goal
 *   simply carries on (no needless cut in the middle of a period).
 */
object GoalHistory {

    /** The goal history after changing the goal to [times] per [period] on [today]. */
    fun change(
        goals: List<Goal>,
        period: GoalPeriod,
        times: Int,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
    ): List<Goal> {
        require(times in Goal.timesRange(period)) { "times $times not allowed for $period" }
        val sorted = goals.sortedBy { it.effectiveFrom }
        val current = sorted.lastOrNull() ?: return listOf(Goal(today, period, times))
        if (current.period == period && current.times == times) return sorted

        val start = maxOf(changeStart(current, today, firstDayOfWeek), current.effectiveFrom)
        if (start > current.effectiveFrom) return sorted + Goal(start, period, times)

        val replaced = sorted.dropLast(1) + Goal(current.effectiveFrom, period, times)
        val before = replaced.getOrNull(replaced.size - 2)
        return if (before != null && before.period == period && before.times == times) replaced.dropLast(1) else replaced
    }

    /** Where a change made on [today] starts, before the "not before the latest row" rule. */
    private fun changeStart(current: Goal, today: LocalDate, firstDayOfWeek: DayOfWeek): LocalDate =
        calendarPeriod(today, current.period, firstDayOfWeek).start
}
