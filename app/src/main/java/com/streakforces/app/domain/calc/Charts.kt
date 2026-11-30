package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.time.startOfWeek
import java.time.DayOfWeek
import java.time.LocalDate

/** One week's bar of a Build habit's chart. */
data class WeekBar(
    /** The week's first day. */
    val weekStart: LocalDate,
    /** Days checked off in this week (0–7). */
    val done: Int,
    /** The weekly goal in effect this week (drawn as a goal line), or null for every-day/monthly goals. */
    val goal: Int?,
    /** The week containing today (still running). */
    val isCurrent: Boolean,
    /** The whole week is before the habit's history began: nothing is drawn. */
    val isBeforeStart: Boolean,
)

/**
 * "Completions per week over the last 12 weeks" (SPEC.md, Habit detail), Build habits:
 * - weeks follow the chosen first day of the week; the last one is the week containing today;
 * - each bar counts the days checked off that week, so it can go from 0 to 7;
 * - weeks that ended before the habit's history began (its creation day, or an earlier
 *   checked-off day) are left empty;
 * - a weekly goal shows as a goal line at that week's target. The goal is the one in effect on
 *   the week's last day (today for the current week), so a change shows from the week it started.
 */
object WeeklyChart {

    const val WEEKS = 12

    fun lastWeeks(
        goals: List<Goal>,
        completions: Set<LocalDate>,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
        weeks: Int = WEEKS,
    ): List<WeekBar> {
        val created = goals.minOfOrNull { it.effectiveFrom } ?: return emptyList()
        val historyStart = minOf(created, completions.minOrNull() ?: created)
        val currentStart = today.startOfWeek(firstDayOfWeek)
        return (weeks - 1 downTo 0).map { back ->
            val start = currentStart.minusWeeks(back.toLong())
            val end = start.plusDays(6)
            val beforeStart = end < historyStart
            val goal = if (beforeStart) null else StreakCalculator.goalOn(goals, minOf(end, today))
            WeekBar(
                weekStart = start,
                done = completions.count { it >= start && it <= end },
                goal = goal?.takeIf { it.period == GoalPeriod.WEEK }?.times,
                isCurrent = back == 0,
                isBeforeStart = beforeStart,
            )
        }
    }

    /** The average of the finished weeks shown (not the current one, not those before the start). Null if none. */
    fun averagePerWeek(bars: List<WeekBar>): Double? {
        val finished = bars.filter { !it.isCurrent && !it.isBeforeStart }
        return if (finished.isEmpty()) null else finished.map { it.done }.average()
    }
}

/** One clean streak's bar of a Quit habit's chart. */
data class StreakBar(
    /** The date the streak started (the start, or a slip), where it happened. */
    val start: LocalDate,
    /** The date of the slip that ended it; null for the current streak. */
    val end: LocalDate?,
    val days: Long,
) {
    val isCurrent: Boolean get() = end == null
}

/** The bars to draw, oldest first, and how many older streaks didn't fit. */
data class StreakBars(val bars: List<StreakBar>, val olderHidden: Int)

/**
 * "The length of each clean streak" (SPEC.md, Habit detail), Quit habits: one bar per stretch
 * from [CleanTimeCalculator.stretches], oldest first, the current one last. Only the newest
 * [MAX_BARS] are shown; [StreakBars.olderHidden] says how many were left out.
 */
object CleanStreakChart {

    const val MAX_BARS = 12

    fun bars(stretches: List<CleanStretch>, max: Int = MAX_BARS): StreakBars {
        val all = stretches.map { StreakBar(it.start.localDate, it.end?.localDate, it.days) }
        val shown = all.takeLast(max)
        return StreakBars(shown, all.size - shown.size)
    }
}
