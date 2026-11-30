package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.time.DateRange
import com.streakforces.app.domain.time.calendarPeriod
import java.time.DayOfWeek
import java.time.LocalDate

/** How a single day/week/month of a Build habit turned out. */
enum class PeriodStatus {
    /** The goal was reached. Adds 1 to the streak. */
    MET,

    /** The period is over and the goal wasn't reached. Ends the streak. */
    MISSED,

    /** A free pass (creation period or a period cut short): not reached, but doesn't end the streak. */
    FREE,

    /** Still running (contains today) and not reached yet. Today is never "missed" until midnight. */
    PENDING,
}

/** One judged day/week/month. [range] can be shorter than the calendar period (see [isPartial]). */
data class PeriodResult(
    val range: DateRange,
    val goal: Goal,
    val done: Int,
    val isPartial: Boolean,
    val status: PeriodStatus,
)

/** A streak counted in [unit]s: days for every-day goals, weeks or months for the others. */
data class Streak(val current: Int, val best: Int, val unit: GoalPeriod) {
    companion object {
        val NONE = Streak(0, 0, GoalPeriod.DAY)
    }
}

/** Progress inside the day/week/month that contains a given date: "1 of 3 this week". */
data class PeriodProgress(val range: DateRange, val period: GoalPeriod, val done: Int, val target: Int) {
    val isMet: Boolean get() = done >= target
}

/**
 * Streak rules for Build habits (SPEC.md, "Changes agreed on 2026-11-27"):
 *
 * - Each goal in the history applies from its `effectiveFrom` date until the next goal starts.
 *   The habit's history starts at its first goal's date (the day it was created), or earlier
 *   if a day before that was checked off afterwards.
 * - A period counts once its goal is reached. A finished period that missed its goal ends the
 *   streak, except for free passes: the period the habit was created in, and any period cut
 *   short by a goal change or a change of the week's first day.
 * - The period containing today is never missed; it only counts once its goal is reached.
 * - Streaks are counted in the current goal's unit. Changing the number of times keeps the
 *   streak going; switching between days, weeks and months starts a new streak.
 * - Best streak = the longest streak ever in the current goal's unit (including the current one).
 */
object StreakCalculator {

    fun streak(
        goals: List<Goal>,
        completions: Set<LocalDate>,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
    ): Streak {
        val currentGoal = goalOn(goals, effectiveToday(goals, completions, today)) ?: return Streak.NONE
        val unit = currentGoal.period

        var runUnit: GoalPeriod? = null
        var run = 0
        val bestByUnit = mutableMapOf<GoalPeriod, Int>()

        for (result in periods(goals, completions, today, firstDayOfWeek)) {
            val periodUnit = result.goal.period
            if (periodUnit != runUnit) {
                runUnit = periodUnit
                run = 0
            }
            when (result.status) {
                PeriodStatus.MET -> run++
                PeriodStatus.MISSED -> run = 0
                PeriodStatus.FREE, PeriodStatus.PENDING -> Unit
            }
            bestByUnit[periodUnit] = maxOf(bestByUnit[periodUnit] ?: 0, run)
        }

        val current = if (runUnit == unit) run else 0
        return Streak(current = current, best = bestByUnit[unit] ?: 0, unit = unit)
    }

    /** Every day/week/month from the start of the habit's history up to the one containing today. */
    fun periods(
        goals: List<Goal>,
        completions: Set<LocalDate>,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
    ): List<PeriodResult> {
        val sorted = goals.sortedBy { it.effectiveFrom }
        if (sorted.isEmpty()) return emptyList()
        val createdDate = sorted.first().effectiveFrom
        val historyStart = minOf(createdDate, completions.minOrNull() ?: createdDate)
        val today = effectiveToday(sorted, completions, today)

        val days = SortedDays(completions)
        val results = mutableListOf<PeriodResult>()
        for ((index, goal) in sorted.withIndex()) {
            val segmentStart = if (index == 0) historyStart else goal.effectiveFrom
            val nextStart = sorted.getOrNull(index + 1)?.effectiveFrom
            val segmentEnd = nextStart?.minusDays(1) ?: LocalDate.MAX
            if (segmentStart > today) break
            if (segmentEnd < segmentStart) continue

            var cursor = segmentStart
            while (cursor <= segmentEnd && cursor <= today) {
                val calendar = calendarPeriod(cursor, goal.period, firstDayOfWeek)
                val range = DateRange(
                    start = maxOf(calendar.start, segmentStart),
                    endInclusive = minOf(calendar.endInclusive, segmentEnd),
                )
                val done = days.countIn(range)
                val isPartial = range != calendar
                val met = done >= goal.times
                val status = when {
                    met -> PeriodStatus.MET
                    range.endInclusive >= today -> PeriodStatus.PENDING
                    isPartial || createdDate in range -> PeriodStatus.FREE
                    else -> PeriodStatus.MISSED
                }
                results += PeriodResult(range, goal, done, isPartial, status)
                cursor = range.endInclusive.plusDays(1)
            }
        }
        return results
    }

    /** "How far along is the day/week/month containing [date]?" for a habit's goal at that date. */
    fun progressOn(
        goals: List<Goal>,
        completions: Set<LocalDate>,
        date: LocalDate,
        firstDayOfWeek: DayOfWeek,
    ): PeriodProgress? {
        val sorted = goals.sortedBy { it.effectiveFrom }
        val goal = goalOn(sorted, date) ?: return null
        val index = sorted.indexOf(goal)
        val calendar = calendarPeriod(date, goal.period, firstDayOfWeek)
        // Only goal changes cut a period short; the first goal also covers days before it.
        val segmentStart = if (index == 0) LocalDate.MIN else goal.effectiveFrom
        val segmentEnd = sorted.getOrNull(index + 1)?.effectiveFrom?.minusDays(1) ?: LocalDate.MAX
        val range = DateRange(maxOf(calendar.start, segmentStart), minOf(calendar.endInclusive, segmentEnd))
        return PeriodProgress(range, goal.period, SortedDays(completions).countIn(range), goal.times)
    }

    /**
     * After a time-zone change "today" can briefly be a day earlier than the last check-in or the
     * creation date (flying west). Judge from the latest of them so the streak doesn't vanish.
     */
    private fun effectiveToday(goals: List<Goal>, completions: Set<LocalDate>, today: LocalDate): LocalDate {
        val created = goals.minOfOrNull { it.effectiveFrom } ?: today
        return maxOf(today, created, completions.maxOrNull() ?: today)
    }

    /** The goal in effect on [date]. Days before the first goal use the first goal. */
    fun goalOn(goals: List<Goal>, date: LocalDate): Goal? {
        val sorted = goals.sortedBy { it.effectiveFrom }
        return sorted.lastOrNull { it.effectiveFrom <= date } ?: sorted.firstOrNull()
    }
}

/** Check-in dates sorted once, so counting the days inside a range is a quick binary search. */
private class SortedDays(dates: Set<LocalDate>) {
    private val epochDays: LongArray = dates.map { it.toEpochDay() }.sorted().toLongArray()

    fun countIn(range: DateRange): Int =
        lowerBound(range.endInclusive.toEpochDay() + 1) - lowerBound(range.start.toEpochDay())

    /** Index of the first stored day that is >= [day]. */
    private fun lowerBound(day: Long): Int {
        var low = 0
        var high = epochDays.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (epochDays[mid] < day) low = mid + 1 else high = mid
        }
        return low
    }
}
