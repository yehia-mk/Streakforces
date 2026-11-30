package com.streakforces.app.domain.time

import com.streakforces.app.domain.model.GoalPeriod
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/** An inclusive range of calendar dates. */
data class DateRange(val start: LocalDate, val endInclusive: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in start..endInclusive
}

/** The first day of the week this date's week starts on. */
fun LocalDate.startOfWeek(firstDayOfWeek: DayOfWeek): LocalDate =
    with(TemporalAdjusters.previousOrSame(firstDayOfWeek))

/** The full calendar day, week or month that contains [date]. */
fun calendarPeriod(date: LocalDate, period: GoalPeriod, firstDayOfWeek: DayOfWeek): DateRange =
    when (period) {
        GoalPeriod.DAY -> DateRange(date, date)
        GoalPeriod.WEEK -> {
            val start = date.startOfWeek(firstDayOfWeek)
            DateRange(start, start.plusDays(6))
        }
        GoalPeriod.MONTH -> DateRange(date.withDayOfMonth(1), date.withDayOfMonth(date.lengthOfMonth()))
    }

/** The week's first day used in the phone's region (e.g. Sunday in the US, Monday in Germany). */
fun regionalFirstDayOfWeek(locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): DayOfWeek =
    WeekFields.of(locale).firstDayOfWeek
