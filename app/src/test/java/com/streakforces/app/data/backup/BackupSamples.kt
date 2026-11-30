package com.streakforces.app.data.backup

import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.model.ThemeMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A backup with every kind of data, shared by the backup tests. */
object BackupSamples {
    private fun date(text: String) = LocalDate.parse(text)
    private fun at(text: String) = Instant.parse(text)

    /** Every day, then 3 a week, then 10 a month; check-ins across a leap day and a new year. */
    val read = HabitWithHistory(
        habit = Habit(
            id = 1, type = HabitType.BUILD, name = "Read 10 pages", emoji = "📚", colorKey = "teal", sortOrder = 0,
            createdAt = at("2024-02-20T08:00:00Z"), archivedAt = null, cleanSince = null, cleanSinceZone = null,
        ),
        goals = listOf(
            Goal(date("2024-02-20"), GoalPeriod.DAY, 1),
            Goal(date("2024-03-04"), GoalPeriod.WEEK, 3),
            Goal(date("2024-04-01"), GoalPeriod.MONTH, 10),
        ),
        completions = setOf(
            date("2024-02-28"), date("2024-02-29"), date("2024-03-01"),
            date("2024-12-31"), date("2025-01-01"), date("2026-11-29"),
        ),
    )

    /** An archived weekly habit with no icon, a name with quotes and emoji, and a millisecond time. */
    val swim = HabitWithHistory(
        habit = Habit(
            id = 4, type = HabitType.BUILD, name = "Swim \"laps\" 🏊 / pool", emoji = null, colorKey = "blue",
            sortOrder = 2, createdAt = at("2026-10-01T09:15:30.123Z"), archivedAt = at("2026-11-20T21:30:00Z"),
            cleanSince = null, cleanSinceZone = null,
        ),
        goals = listOf(Goal(date("2026-10-01"), GoalPeriod.WEEK, 6)),
        completions = setOf(date("2026-10-02")),
    )

    /** A Quit habit with slips in two time zones, one with a note. */
    val smoking = HabitWithHistory(
        habit = Habit(
            id = 2, type = HabitType.QUIT, name = "Smoking", emoji = "🚬", colorKey = "red", sortOrder = 1,
            createdAt = at("2026-01-01T22:00:00Z"), archivedAt = null,
            cleanSince = at("2026-01-01T22:00:00Z"), cleanSinceZone = "Africa/Cairo",
        ),
        slips = listOf(
            Slip(id = 3, occurredAt = at("2026-03-10T23:15:00Z"), zone = ZoneId.of("Africa/Cairo"), note = "stress\nat \"work\""),
            Slip(id = 7, occurredAt = at("2026-06-01T04:00:00Z"), zone = ZoneId.of("America/Los_Angeles"), note = null),
        ),
    )

    val data = BackupData(
        exportedAt = at("2026-11-29T21:45:10Z"),
        appVersion = "0.1.0",
        settings = AppSettings(theme = ThemeMode.DARK, firstDayOfWeek = DayOfWeek.SATURDAY),
        habits = listOf(read, smoking, swim),
    )
}
