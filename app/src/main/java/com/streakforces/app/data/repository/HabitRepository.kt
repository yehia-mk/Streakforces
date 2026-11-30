package com.streakforces.app.data.repository

import com.streakforces.app.data.db.CompletionDao
import com.streakforces.app.data.db.CompletionEntity
import com.streakforces.app.data.db.HabitDao
import com.streakforces.app.data.db.HabitEntity
import com.streakforces.app.data.db.HabitGoalEntity
import com.streakforces.app.data.db.SlipDao
import com.streakforces.app.data.db.SlipEntity
import com.streakforces.app.domain.calc.GoalHistory
import com.streakforces.app.domain.calc.QuitRules
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.time.TimeSource
import com.streakforces.app.domain.time.zoneIdOrUtc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Reads and changes habits. Screens talk to this, never to the database directly. */
interface HabitRepository {
    fun observeActiveHabits(): Flow<List<Habit>>

    /** Active habits (in display order) with their goal history and check-ins. */
    fun observeActiveHabitsWithHistory(): Flow<List<HabitWithHistory>>

    /** Archived habits, most recently archived first. */
    fun observeArchivedHabits(): Flow<List<Habit>>

    /** One habit (active or archived) with its full history, or null if it doesn't exist. */
    suspend fun getHabit(id: Long): HabitWithHistory?

    /** One habit (active or archived) with its full history, live. Emits null once it's deleted. */
    fun observeHabit(id: Long): Flow<HabitWithHistory?>

    /** Adds a Build habit whose first goal starts today. Returns its ID. */
    suspend fun addBuildHabit(
        name: String,
        emoji: String? = null,
        colorKey: String = DEFAULT_COLOR_KEY,
        period: GoalPeriod = GoalPeriod.DAY,
        times: Int = 1,
    ): Long

    /**
     * Adds a Quit habit, clean since [cleanSince] (which must not be in the future), in the
     * phone's current time zone. Returns its ID.
     */
    suspend fun addQuitHabit(
        name: String,
        emoji: String? = null,
        colorKey: String = DEFAULT_COLOR_KEY,
        cleanSince: Instant,
    ): Long

    /**
     * Logs a slip at [occurredAt] in the phone's current time zone. It must be between the
     * habit's "clean since" moment and now; otherwise nothing is saved and an
     * [IllegalArgumentException] is thrown. Returns the slip's ID (used for Undo).
     */
    suspend fun addSlip(habitId: Long, occurredAt: Instant, note: String?): Long

    /** Deletes one slip (Undo, or removing it from the history). */
    suspend fun deleteSlip(slipId: Long)

    /** Marks [date] as done (or not done) for a Build habit. Doing it twice is harmless. */
    suspend fun setCompleted(habitId: Long, date: LocalDate, completed: Boolean)

    /**
     * Saves an edited Build habit. A new goal applies from the current day/week/month on, and
     * past periods keep the old one (see [GoalHistory.change]).
     */
    suspend fun updateBuildHabit(
        id: Long,
        name: String,
        emoji: String?,
        colorKey: String,
        period: GoalPeriod,
        times: Int,
        firstDayOfWeek: DayOfWeek,
    )

    /**
     * Saves an edited Quit habit. [cleanSince] must not be in the future or after the first
     * logged slip; otherwise nothing is saved and an [IllegalArgumentException] is thrown.
     */
    suspend fun updateQuitHabit(id: Long, name: String, emoji: String?, colorKey: String, cleanSince: Instant)

    /** Hides a habit from Today and Stats. Its history is kept. */
    suspend fun archiveHabit(id: Long)

    /** Brings an archived habit back, with all its history, in its old place. */
    suspend fun restoreHabit(id: Long)

    /** Permanently deletes a habit and all its history. */
    suspend fun deleteHabit(id: Long)

    companion object {
        const val DEFAULT_COLOR_KEY = "teal"
    }
}

class RoomHabitRepository(
    private val habitDao: HabitDao,
    private val completionDao: CompletionDao,
    private val slipDao: SlipDao,
    private val timeSource: TimeSource,
) : HabitRepository {

    override fun observeActiveHabits(): Flow<List<Habit>> =
        habitDao.observeActiveHabits().map { list -> list.map { it.toDomain() } }

    override fun observeActiveHabitsWithHistory(): Flow<List<HabitWithHistory>> =
        combine(
            habitDao.observeActiveHabits(),
            habitDao.observeAllGoals(),
            completionDao.observeAll(),
            slipDao.observeAll(),
        ) { habits, goals, completions, slips ->
            val goalsByHabit = goals.groupBy({ it.habitId }, { it.toDomain() })
            val datesByHabit = completions.groupBy({ it.habitId }, { it.date })
            val slipsByHabit = slips.groupBy({ it.habitId }, { it.toDomain() })
            habits.map { habit ->
                HabitWithHistory(
                    habit = habit.toDomain(),
                    goals = goalsByHabit[habit.id].orEmpty(),
                    completions = datesByHabit[habit.id].orEmpty().toSet(),
                    slips = slipsByHabit[habit.id].orEmpty(),
                )
            }
        }

    override fun observeArchivedHabits(): Flow<List<Habit>> =
        habitDao.observeArchivedHabits().map { list -> list.map { it.toDomain() } }

    override suspend fun getHabit(id: Long): HabitWithHistory? {
        val habit = habitDao.getHabit(id) ?: return null
        return HabitWithHistory(
            habit = habit.toDomain(),
            goals = habitDao.getGoals(id).map { it.toDomain() },
            completions = completionDao.getDates(id).toSet(),
            slips = slipDao.getForHabit(id).map { it.toDomain() },
        )
    }

    override fun observeHabit(id: Long): Flow<HabitWithHistory?> =
        combine(
            habitDao.observeHabit(id),
            habitDao.observeGoals(id),
            completionDao.observeForHabit(id),
            slipDao.observeForHabit(id),
        ) { habit, goals, completions, slips ->
            habit?.let {
                HabitWithHistory(
                    habit = it.toDomain(),
                    goals = goals.map { goal -> goal.toDomain() },
                    completions = completions.mapTo(HashSet()) { completion -> completion.date },
                    slips = slips.map { slip -> slip.toDomain() },
                )
            }
        }

    override suspend fun addBuildHabit(
        name: String,
        emoji: String?,
        colorKey: String,
        period: GoalPeriod,
        times: Int,
    ): Long {
        require(times in Goal.timesRange(period)) { "times $times not allowed for $period" }
        val habit = HabitEntity(
            type = HabitType.BUILD,
            name = name.trim(),
            emoji = emoji,
            colorKey = colorKey,
            sortOrder = habitDao.maxSortOrder() + 1,
            createdAt = timeSource.now(),
            archivedAt = null,
            cleanSince = null,
            cleanSinceZone = null,
        )
        val goal = HabitGoalEntity(
            habitId = 0, // filled in by insertHabitWithGoal
            effectiveFrom = timeSource.today(),
            period = period,
            times = times,
        )
        return habitDao.insertHabitWithGoal(habit, goal)
    }

    override suspend fun addQuitHabit(
        name: String,
        emoji: String?,
        colorKey: String,
        cleanSince: Instant,
    ): Long {
        require(QuitRules.checkCleanSince(cleanSince, timeSource.now()) == null) { "clean since is in the future" }
        val habit = HabitEntity(
            type = HabitType.QUIT,
            name = name.trim(),
            emoji = emoji,
            colorKey = colorKey,
            sortOrder = habitDao.maxSortOrder() + 1,
            createdAt = timeSource.now(),
            archivedAt = null,
            cleanSince = cleanSince,
            cleanSinceZone = timeSource.zone().id,
        )
        return habitDao.insertHabitWithGoal(habit, goal = null)
    }

    override suspend fun addSlip(habitId: Long, occurredAt: Instant, note: String?): Long {
        val habit = requireNotNull(habitDao.getHabit(habitId)) { "no habit $habitId" }
        require(habit.type == HabitType.QUIT && habit.cleanSince != null) { "habit $habitId is not a Quit habit" }
        val problem = QuitRules.checkSlipTime(occurredAt, habit.cleanSince, timeSource.now())
        require(problem == null) { "slip time rejected: $problem" }
        return slipDao.insert(
            SlipEntity(
                habitId = habitId,
                occurredAt = occurredAt,
                zoneId = timeSource.zone().id,
                note = QuitRules.cleanNote(note),
            ),
        )
    }

    override suspend fun deleteSlip(slipId: Long) = slipDao.delete(slipId)

    override suspend fun setCompleted(habitId: Long, date: LocalDate, completed: Boolean) {
        if (completed) {
            completionDao.insert(CompletionEntity(habitId, date))
        } else {
            completionDao.delete(habitId, date)
        }
    }

    override suspend fun updateBuildHabit(
        id: Long,
        name: String,
        emoji: String?,
        colorKey: String,
        period: GoalPeriod,
        times: Int,
        firstDayOfWeek: DayOfWeek,
    ) {
        val habit = requireNotNull(habitDao.getHabit(id)) { "no habit $id" }
        require(habit.type == HabitType.BUILD) { "habit $id is not a Build habit" }
        val oldGoals = habitDao.getGoals(id).map { it.toDomain() }
        val newGoals = GoalHistory.change(oldGoals, period, times, timeSource.today(), firstDayOfWeek)
        habitDao.updateHabitAndGoals(
            habit = habit.copy(name = name.trim(), emoji = emoji, colorKey = colorKey),
            goals = newGoals.takeIf { it != oldGoals }?.map { it.toEntity(id) },
        )
    }

    override suspend fun updateQuitHabit(id: Long, name: String, emoji: String?, colorKey: String, cleanSince: Instant) {
        val habit = requireNotNull(habitDao.getHabit(id)) { "no habit $id" }
        require(habit.type == HabitType.QUIT) { "habit $id is not a Quit habit" }
        val firstSlip = slipDao.getForHabit(id).minOfOrNull { it.occurredAt }
        val problem = QuitRules.checkCleanSince(cleanSince, timeSource.now(), firstSlip)
        require(problem == null) { "clean since rejected: $problem" }
        val moved = cleanSince != habit.cleanSince
        habitDao.updateHabitAndGoals(
            habit = habit.copy(
                name = name.trim(),
                emoji = emoji,
                colorKey = colorKey,
                cleanSince = cleanSince,
                // A moved start happened on the phone's clock, so it takes the phone's zone.
                cleanSinceZone = if (moved) timeSource.zone().id else habit.cleanSinceZone,
            ),
            goals = null,
        )
    }

    override suspend fun archiveHabit(id: Long) = habitDao.setArchivedAt(id, timeSource.now())

    override suspend fun restoreHabit(id: Long) = habitDao.setArchivedAt(id, null)

    override suspend fun deleteHabit(id: Long) = habitDao.deleteHabit(id)
}

internal fun HabitEntity.toDomain() = Habit(
    id = id,
    type = type,
    name = name,
    emoji = emoji,
    colorKey = colorKey,
    sortOrder = sortOrder,
    createdAt = createdAt,
    archivedAt = archivedAt,
    cleanSince = cleanSince,
    cleanSinceZone = cleanSinceZone,
)

internal fun SlipEntity.toDomain() = Slip(id = id, occurredAt = occurredAt, zone = zoneIdOrUtc(zoneId), note = note)

internal fun HabitGoalEntity.toDomain() = Goal(effectiveFrom = effectiveFrom, period = period, times = times)

internal fun Goal.toEntity(habitId: Long) =
    HabitGoalEntity(habitId = habitId, effectiveFrom = effectiveFrom, period = period, times = times)
