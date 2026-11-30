package com.streakforces.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import java.time.Instant
import java.time.LocalDate

// Database schema v1. NEVER change these classes without bumping the database version
// and writing a Migration + migration test (users' data must never be deleted or reset).

@Entity(tableName = "habit")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: HabitType,
    val name: String,
    val emoji: String?,
    @ColumnInfo(name = "color_key") val colorKey: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "archived_at") val archivedAt: Instant?,
    /** Quit habits: start of the clean streak (exact moment) and its time zone ID. */
    @ColumnInfo(name = "clean_since") val cleanSince: Instant?,
    @ColumnInfo(name = "clean_since_zone") val cleanSinceZone: String?,
)

/**
 * Goal history of a Build habit. A goal applies from [effectiveFrom] until the next row's date.
 * The first row's date is the day the habit was created; later rows start at the beginning
 * of the period (week/month) in which the goal was changed.
 */
@Entity(
    tableName = "habit_goal",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["habit_id", "effective_from"], unique = true)],
)
data class HabitGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "habit_id") val habitId: Long,
    @ColumnInfo(name = "effective_from") val effectiveFrom: LocalDate,
    val period: GoalPeriod,
    val times: Int,
)

/** One row per calendar day a Build habit was done. */
@Entity(
    tableName = "completion",
    primaryKeys = ["habit_id", "date"],
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CompletionEntity(
    @ColumnInfo(name = "habit_id") val habitId: Long,
    val date: LocalDate,
)

/** A logged slip of a Quit habit: the exact moment, the time zone it happened in, and a note. */
@Entity(
    tableName = "slip",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["habit_id", "occurred_at"])],
)
data class SlipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "habit_id") val habitId: Long,
    @ColumnInfo(name = "occurred_at") val occurredAt: Instant,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    val note: String?,
)
