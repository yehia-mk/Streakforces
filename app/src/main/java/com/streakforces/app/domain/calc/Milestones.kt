package com.streakforces.app.domain.calc

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Badges for clean streaks (SPEC.md). Months and years follow the calendar: Jan 15 → Feb 15,
 * Jan 31 → Feb 28 (or 29), and a start on Feb 29 reaches "1 year" on Feb 28 of the next year.
 */
enum class Milestone(val amount: Long, val unit: ChronoUnit) {
    DAY_1(1, ChronoUnit.DAYS),
    DAYS_3(3, ChronoUnit.DAYS),
    WEEK_1(1, ChronoUnit.WEEKS),
    WEEKS_2(2, ChronoUnit.WEEKS),
    MONTH_1(1, ChronoUnit.MONTHS),
    MONTHS_3(3, ChronoUnit.MONTHS),
    MONTHS_6(6, ChronoUnit.MONTHS),
    YEAR_1(1, ChronoUnit.YEARS),
    ;

    /** The date this badge is earned for a streak that started on [start]. */
    fun reachedOn(start: LocalDate): LocalDate = start.plus(amount, unit)

    companion object {
        /** Badges earned by [today] for a streak that started on [start], smallest first. */
        fun reached(start: LocalDate, today: LocalDate): List<Milestone> =
            entries.filter { it.reachedOn(start) <= today }

        /** The biggest badge earned so far, or null before the first day. */
        fun latest(start: LocalDate, today: LocalDate): Milestone? = reached(start, today).lastOrNull()

        /** The next badge to earn, or null once every badge is earned. */
        fun next(start: LocalDate, today: LocalDate): Milestone? =
            entries.firstOrNull { it.reachedOn(start) > today }

        /** Every badge for a streak that started on [start]: when it was (or will be) earned. */
        fun all(start: LocalDate, today: LocalDate): List<BadgeStatus> =
            entries.map { BadgeStatus(it, it.reachedOn(start), isEarned = it.reachedOn(start) <= today) }
    }
}

/** One badge of the current clean streak: earned on [date], or to be earned on it. */
data class BadgeStatus(val milestone: Milestone, val date: LocalDate, val isEarned: Boolean)
