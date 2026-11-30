package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.time.monthGrid
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime

/** What a calendar day shows. */
enum class DayMark {
    /** Nothing to show: before the habit's history, in the future, or a Build day not done (and not missed). */
    NONE,

    /** Build: checked off. */
    DONE,

    /** Build, every-day goal: a finished day that wasn't done (shown as a soft outline). */
    MISSED,

    /** Quit: a day of the clean history without a slip. */
    CLEAN,

    /** Quit: one or more slips happened on this date. */
    SLIP,
}

/** One day cell of a month calendar. */
data class CalendarDay(
    val date: LocalDate,
    val mark: DayMark,
    val isToday: Boolean,
    val isFuture: Boolean,
    /** Quit: how many slips happened on this date. */
    val slips: Int = 0,
)

/** One row of the calendar. [days] has 7 entries; null = a day of the previous or next month. */
data class CalendarWeek(
    val days: List<CalendarDay?>,
    /** Weekly goals: this row's week met its goal (shown as ✓ at the end of the row). */
    val goalMet: Boolean = false,
)

/** A monthly goal's result for the month shown: "8 of 10", met or not. */
data class MonthGoalResult(val done: Int, val target: Int, val isMet: Boolean, val isRunning: Boolean)

data class CalendarMonth(
    val month: YearMonth,
    val weeks: List<CalendarWeek>,
    /** True when a weekly goal applied in this month, so the calendar keeps a column for ✓ marks. */
    val showWeekColumn: Boolean = false,
    /** Set when a monthly goal applied in this month. */
    val monthGoal: MonthGoalResult? = null,
)

/** Month calendars for a habit. [firstMonth]..[lastMonth] are the months worth showing. */
interface HabitCalendar {
    val firstMonth: YearMonth
    val lastMonth: YearMonth
    fun month(month: YearMonth): CalendarMonth
}

/**
 * Build habit calendar. Days are judged exactly like streaks ([StreakCalculator.periods]):
 * - every checked-off day is DONE;
 * - an every-day goal's finished, not-done day is MISSED, except free passes (the creation day);
 * - a week (or month) that met a weekly (monthly) goal gets a ✓. Missed weeks get no mark.
 */
class BuildCalendar(
    goals: List<Goal>,
    private val completions: Set<LocalDate>,
    private val today: LocalDate,
    private val firstDayOfWeek: DayOfWeek,
) : HabitCalendar {

    private val periods = StreakCalculator.periods(goals, completions, today, firstDayOfWeek)

    private val missedDays: Set<LocalDate> = periods
        .filter { it.goal.period == GoalPeriod.DAY && it.status == PeriodStatus.MISSED }
        .mapTo(HashSet()) { it.range.start }

    private val weekPeriods = periods.filter { it.goal.period == GoalPeriod.WEEK }
    private val monthPeriods = periods.filter { it.goal.period == GoalPeriod.MONTH }

    override val firstMonth: YearMonth =
        YearMonth.from(periods.firstOrNull()?.range?.start ?: completions.minOrNull() ?: today)

    override val lastMonth: YearMonth = YearMonth.from(maxOf(today, completions.maxOrNull() ?: today))

    override fun month(month: YearMonth): CalendarMonth {
        val weeks = monthGrid(month, firstDayOfWeek).map { dates ->
            CalendarWeek(
                days = dates.map { date -> if (YearMonth.from(date) == month) day(date) else null },
                goalMet = weekPeriods.any { it.status == PeriodStatus.MET && it.range.start in dates },
            )
        }
        val start = month.atDay(1)
        val end = month.atEndOfMonth()
        val monthResult = monthPeriods.lastOrNull { it.range.start <= end && it.range.endInclusive >= start }
        return CalendarMonth(
            month = month,
            weeks = weeks,
            showWeekColumn = weekPeriods.any { it.range.start <= end && it.range.endInclusive >= start },
            monthGoal = monthResult?.let {
                MonthGoalResult(
                    done = it.done,
                    target = it.goal.times,
                    isMet = it.status == PeriodStatus.MET,
                    isRunning = today in it.range.start..it.range.endInclusive,
                )
            },
        )
    }

    private fun day(date: LocalDate): CalendarDay {
        val mark = when {
            date in completions -> DayMark.DONE
            date in missedDays -> DayMark.MISSED
            else -> DayMark.NONE
        }
        return CalendarDay(date = date, mark = mark, isToday = date == today, isFuture = date > today)
    }
}

/**
 * Quit habit calendar: days from "clean since" up to today are CLEAN, and days with a slip
 * (on the date where it happened, like the clean counter) are SLIP. Slips after "now" (a clock
 * change) are ignored, as everywhere else.
 */
class QuitCalendar(
    private val cleanSince: Moment,
    slips: List<Slip>,
    now: ZonedDateTime,
    private val firstDayOfWeek: DayOfWeek,
) : HabitCalendar {

    private val today = now.toLocalDate()
    private val start = cleanSince.localDate

    private val slipsByDate: Map<LocalDate, Int> = slips
        .filter { it.occurredAt >= cleanSince.at && it.occurredAt <= now.toInstant() }
        .groupingBy { Moment(it.occurredAt, it.zone).localDate }
        .eachCount()

    override val firstMonth: YearMonth = YearMonth.from(minOf(start, today))
    override val lastMonth: YearMonth = YearMonth.from(maxOf(today, slipsByDate.keys.maxOrNull() ?: today))

    override fun month(month: YearMonth): CalendarMonth = CalendarMonth(
        month = month,
        weeks = monthGrid(month, firstDayOfWeek).map { dates ->
            CalendarWeek(days = dates.map { date -> if (YearMonth.from(date) == month) day(date) else null })
        },
    )

    private fun day(date: LocalDate): CalendarDay {
        val count = slipsByDate[date] ?: 0
        val mark = when {
            count > 0 -> DayMark.SLIP
            date < start || date > today -> DayMark.NONE
            else -> DayMark.CLEAN
        }
        return CalendarDay(date = date, mark = mark, isToday = date == today, isFuture = date > today, slips = count)
    }
}
