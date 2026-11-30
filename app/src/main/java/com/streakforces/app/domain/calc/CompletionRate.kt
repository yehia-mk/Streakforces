package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/** A Build habit's completion rates, as fractions from 0.0 to 1.0. Null = nothing to judge yet. */
data class CompletionRates(val last30Days: Double?, val allTime: Double?)

/**
 * Completion % rules (SPEC.md "How the numbers work", plus "Rules added in M5"):
 * - Each day/week/month scores how much of its goal was reached, capped at 100%
 *   (2 of 3 = 67%, 5 of 3 = 100%). The rate is the average of those scores.
 * - The period containing today counts only once its goal is met (today is never judged early).
 * - Free passes (the period the habit was created in, and periods cut short by a goal change)
 *   count only when their goal was met, so they can raise the rate but never lower it.
 * - "Last 30 days" = periods that ended in the 30 days up to today (today included), plus the
 *   current period once its goal is met. "All time" = the whole history.
 */
object CompletionRate {

    const val WINDOW_DAYS = 30L

    fun of(goals: List<Goal>, completions: Set<LocalDate>, today: LocalDate, firstDayOfWeek: DayOfWeek): CompletionRates {
        val periods = StreakCalculator.periods(goals, completions, today, firstDayOfWeek)
        val windowStart = today.minusDays(WINDOW_DAYS - 1)
        return CompletionRates(
            last30Days = average(periods.filter { it.range.endInclusive >= windowStart }),
            allTime = average(periods),
        )
    }

    /** One period's score, or null when it doesn't count (still running, or an unused free pass). */
    fun score(period: PeriodResult): Double? = when (period.status) {
        PeriodStatus.MET -> 1.0
        PeriodStatus.MISSED -> period.done.coerceAtMost(period.goal.times).toDouble() / period.goal.times
        PeriodStatus.FREE, PeriodStatus.PENDING -> null
    }

    private fun average(periods: List<PeriodResult>): Double? {
        val scores = periods.mapNotNull { score(it) }
        return if (scores.isEmpty()) null else scores.average()
    }

    /** 0.666 → 67 (whole percent, rounded half up). */
    fun percent(rate: Double): Int = (rate * 100).roundToInt()
}
