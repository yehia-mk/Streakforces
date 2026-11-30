package com.streakforces.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface HabitDao {
    @Insert
    suspend fun insertHabit(habit: HabitEntity): Long

    @Insert
    suspend fun insertGoal(goal: HabitGoalEntity): Long

    /** Adds a habit together with its first goal (if any) in one step. Returns the new habit ID. */
    @Transaction
    suspend fun insertHabitWithGoal(habit: HabitEntity, goal: HabitGoalEntity?): Long {
        val id = insertHabit(habit)
        if (goal != null) insertGoal(goal.copy(habitId = id))
        return id
    }

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    @Query("SELECT * FROM habit WHERE id = :id")
    suspend fun getHabit(id: Long): HabitEntity?

    @Query("SELECT * FROM habit WHERE id = :id")
    fun observeHabit(id: Long): Flow<HabitEntity?>

    /** Habits shown on Today: not archived, in the user's order. */
    @Query("SELECT * FROM habit WHERE archived_at IS NULL ORDER BY sort_order, id")
    fun observeActiveHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habit WHERE archived_at IS NOT NULL ORDER BY archived_at DESC")
    fun observeArchivedHabits(): Flow<List<HabitEntity>>

    @Query("UPDATE habit SET archived_at = :archivedAt WHERE id = :id")
    suspend fun setArchivedAt(id: Long, archivedAt: Instant?)

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM habit")
    suspend fun maxSortOrder(): Int

    /** Permanently deletes the habit; its goals, completions and slips go with it (CASCADE). */
    @Query("DELETE FROM habit WHERE id = :id")
    suspend fun deleteHabit(id: Long)

    @Query("SELECT * FROM habit_goal WHERE habit_id = :habitId ORDER BY effective_from")
    fun observeGoals(habitId: Long): Flow<List<HabitGoalEntity>>

    @Query("SELECT * FROM habit_goal WHERE habit_id = :habitId ORDER BY effective_from")
    suspend fun getGoals(habitId: Long): List<HabitGoalEntity>

    @Query("DELETE FROM habit_goal WHERE habit_id = :habitId")
    suspend fun deleteGoals(habitId: Long)

    @Insert
    suspend fun insertGoals(goals: List<HabitGoalEntity>)

    /**
     * Saves an edited habit and, for Build habits, its whole goal history ([goals] = null keeps
     * the goals as they are). One transaction, so a habit never ends up without its goals.
     */
    @Transaction
    suspend fun updateHabitAndGoals(habit: HabitEntity, goals: List<HabitGoalEntity>?) {
        updateHabit(habit)
        if (goals != null) {
            deleteGoals(habit.id)
            insertGoals(goals.map { it.copy(id = 0, habitId = habit.id) })
        }
    }

    @Query("SELECT * FROM habit_goal ORDER BY habit_id, effective_from")
    fun observeAllGoals(): Flow<List<HabitGoalEntity>>
}

@Dao
interface CompletionDao {
    /** Marking a day done twice keeps a single row. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(completion: CompletionEntity)

    @Query("DELETE FROM completion WHERE habit_id = :habitId AND date = :date")
    suspend fun delete(habitId: Long, date: LocalDate)

    @Query("SELECT * FROM completion WHERE habit_id = :habitId ORDER BY date")
    fun observeForHabit(habitId: Long): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completion WHERE date BETWEEN :from AND :to ORDER BY habit_id, date")
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completion ORDER BY habit_id, date")
    fun observeAll(): Flow<List<CompletionEntity>>

    @Query("SELECT date FROM completion WHERE habit_id = :habitId ORDER BY date")
    suspend fun getDates(habitId: Long): List<LocalDate>
}

@Dao
interface SlipDao {
    @Insert
    suspend fun insert(slip: SlipEntity): Long

    @Query("DELETE FROM slip WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM slip WHERE habit_id = :habitId ORDER BY occurred_at")
    fun observeForHabit(habitId: Long): Flow<List<SlipEntity>>

    @Query("SELECT * FROM slip ORDER BY habit_id, occurred_at")
    fun observeAll(): Flow<List<SlipEntity>>

    @Query("SELECT * FROM slip WHERE habit_id = :habitId ORDER BY occurred_at")
    suspend fun getForHabit(habitId: Long): List<SlipEntity>
}

/** Everything in the database at one moment (for Export). */
data class DatabaseSnapshot(
    val habits: List<HabitEntity>,
    val goals: List<HabitGoalEntity>,
    val completions: List<CompletionEntity>,
    val slips: List<SlipEntity>,
)

/** Reads and replaces all data at once, for backup Export and Import. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM habit ORDER BY sort_order, id")
    suspend fun getAllHabits(): List<HabitEntity>

    @Query("SELECT * FROM habit_goal ORDER BY habit_id, effective_from")
    suspend fun getAllGoals(): List<HabitGoalEntity>

    @Query("SELECT * FROM completion ORDER BY habit_id, date")
    suspend fun getAllCompletions(): List<CompletionEntity>

    @Query("SELECT * FROM slip ORDER BY habit_id, occurred_at")
    suspend fun getAllSlips(): List<SlipEntity>

    /** All four tables read in one transaction, so a check-in made meanwhile can't split them. */
    @Transaction
    suspend fun snapshot(): DatabaseSnapshot =
        DatabaseSnapshot(getAllHabits(), getAllGoals(), getAllCompletions(), getAllSlips())

    @Query("DELETE FROM slip")
    suspend fun deleteAllSlips()

    @Query("DELETE FROM completion")
    suspend fun deleteAllCompletions()

    @Query("DELETE FROM habit_goal")
    suspend fun deleteAllGoals()

    @Query("DELETE FROM habit")
    suspend fun deleteAllHabits()

    @Insert
    suspend fun insertHabits(habits: List<HabitEntity>)

    @Insert
    suspend fun insertGoals(goals: List<HabitGoalEntity>)

    @Insert
    suspend fun insertCompletions(completions: List<CompletionEntity>)

    @Insert
    suspend fun insertSlips(slips: List<SlipEntity>)

    /**
     * Replaces all data with [snapshot] in one transaction: if any insert fails, the old data
     * stays exactly as it was. Habit and slip IDs are kept as given.
     */
    @Transaction
    suspend fun replaceAll(snapshot: DatabaseSnapshot) {
        deleteAllSlips()
        deleteAllCompletions()
        deleteAllGoals()
        deleteAllHabits()
        insertHabits(snapshot.habits)
        insertGoals(snapshot.goals)
        insertCompletions(snapshot.completions)
        insertSlips(snapshot.slips)
    }
}
