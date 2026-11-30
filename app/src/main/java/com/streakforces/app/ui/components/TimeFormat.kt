package com.streakforces.app.ui.components

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// The app is English-only (SPEC.md), so dates and times are always formatted in English.
private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
private val shortDateWithYear = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)
private val time12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val time24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val monthDay = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val monthDayYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** "Today", "Yesterday", "Thu, Nov 26", or "Fri, Dec 4, 2025" in another year. */
fun formatShortDate(date: LocalDate, today: LocalDate, todayLabel: String, yesterdayLabel: String): String = when (date) {
    today -> todayLabel
    today.minusDays(1) -> yesterdayLabel
    else -> date.format(if (date.year == today.year) shortDate else shortDateWithYear)
}

/** "6:05 PM", or "18:05" when the phone uses the 24-hour clock. */
fun formatTime(time: LocalTime, is24Hour: Boolean): String = time.format(if (is24Hour) time24 else time12)

/** "November 2026". */
fun formatMonthTitle(month: YearMonth): String = month.format(monthTitle)

/** "Mon". */
fun formatWeekdayShort(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

/** "Dec 5", or "Jan 3, 2028" in another year than [today]'s. */
fun formatMonthDay(date: LocalDate, today: LocalDate): String =
    date.format(if (date.year == today.year) monthDay else monthDayYear)

/** "Nov 29, 2026" (always with the year). */
fun formatLongDate(date: LocalDate): String = date.format(monthDayYear)

/** "Monday". */
fun formatWeekdayFull(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
