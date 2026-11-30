package com.streakforces.app.ui.today

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The app is English-only (SPEC.md), so the date is always formatted in English,
// whatever language the phone uses.
private val dayHeaderFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)

/** "Saturday, November 28". */
fun formatDayHeader(date: LocalDate): String = date.format(dayHeaderFormatter)
