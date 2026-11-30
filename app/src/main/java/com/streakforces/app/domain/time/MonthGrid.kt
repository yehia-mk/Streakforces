package com.streakforces.app.domain.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * The weeks a month calendar shows: full weeks (7 dates each) starting on [firstDayOfWeek],
 * from the week holding the 1st to the week holding the last day. Dates outside [month] fill
 * the first and last rows; a calendar shows them as blanks. Always 4 to 6 rows.
 */
fun monthGrid(month: YearMonth, firstDayOfWeek: DayOfWeek): List<List<LocalDate>> {
    val first = month.atDay(1).startOfWeek(firstDayOfWeek)
    val last = month.atEndOfMonth()
    val weeks = mutableListOf<List<LocalDate>>()
    var start = first
    while (start <= last) {
        weeks += (0L until 7L).map { start.plusDays(it) }
        start = start.plusWeeks(1)
    }
    return weeks
}

/** The 7 weekdays in calendar order, starting with [firstDayOfWeek]. */
fun weekDays(firstDayOfWeek: DayOfWeek): List<DayOfWeek> = (0L until 7L).map { firstDayOfWeek.plus(it) }

/** Every month from [from] to [to], both included (empty if [to] is before [from]). */
fun monthsBetween(from: YearMonth, to: YearMonth): List<YearMonth> =
    generateSequence(from) { it.plusMonths(1) }.takeWhile { it <= to }.toList()
