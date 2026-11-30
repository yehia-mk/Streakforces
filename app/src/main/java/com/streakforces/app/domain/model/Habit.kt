package com.streakforces.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HabitType {
    /** A good habit to build (checked off on days it's done). */
    BUILD,

    /** A bad habit to quit (tracked as time since the last slip). */
    QUIT,
}

/** The unit a Build habit's goal is measured in. */
enum class GoalPeriod { DAY, WEEK, MONTH }

/**
 * A Build habit's goal: [times] days per [period]. "Every day" is `DAY` with times = 1.
 * Goals are kept as a history; each one applies from [effectiveFrom] until the next one starts.
 */
data class Goal(
    val effectiveFrom: LocalDate,
    val period: GoalPeriod,
    val times: Int,
) {
    val isEveryDay: Boolean get() = period == GoalPeriod.DAY

    companion object {
        /** Allowed "times" per period (SPEC.md): every day, 1–6 a week, 1–28 a month. */
        fun timesRange(period: GoalPeriod): IntRange = when (period) {
            GoalPeriod.DAY -> 1..1
            GoalPeriod.WEEK -> 1..6
            GoalPeriod.MONTH -> 1..28
        }

        fun everyDay(from: LocalDate) = Goal(from, GoalPeriod.DAY, 1)
    }
}

/** A logged slip of a Quit habit: the exact moment, the time zone it happened in, and a note. */
data class Slip(
    val id: Long,
    val occurredAt: Instant,
    val zone: ZoneId,
    val note: String?,
)

/** A habit with its history: goals and check-ins (Build) or slips (Quit). */
data class HabitWithHistory(
    val habit: Habit,
    val goals: List<Goal> = emptyList(),
    val completions: Set<LocalDate> = emptySet(),
    val slips: List<Slip> = emptyList(),
)

data class Habit(
    val id: Long,
    val type: HabitType,
    val name: String,
    val emoji: String?,
    val colorKey: String,
    val sortOrder: Int,
    val createdAt: Instant,
    val archivedAt: Instant?,
    /** Quit habits only: when the clean streak started, and in which time zone. */
    val cleanSince: Instant?,
    val cleanSinceZone: String?,
)
