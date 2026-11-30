package com.streakforces.app.testutil

import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.domain.calc.GoalHistory
import com.streakforces.app.domain.calc.QuitRules
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** In-memory stand-in for the Room repository, following the same rules. */
class FakeHabitRepository(private val time: TimeSource) : HabitRepository {
    val items = MutableStateFlow<List<HabitWithHistory>>(emptyList())
    private var nextSlipId = 1L

    override fun observeActiveHabits(): Flow<List<Habit>> =
        observeActiveHabitsWithHistory().map { list -> list.map { it.habit } }

    override fun observeActiveHabitsWithHistory(): Flow<List<HabitWithHistory>> =
        items.map { list -> list.filter { it.habit.archivedAt == null }.sortedBy { it.habit.sortOrder } }

    override fun observeArchivedHabits(): Flow<List<Habit>> =
        items.map { list -> list.mapNotNull { it.habit.takeIf { h -> h.archivedAt != null } }.sortedByDescending { it.archivedAt } }

    override suspend fun getHabit(id: Long): HabitWithHistory? = items.value.firstOrNull { it.habit.id == id }

    override fun observeHabit(id: Long): Flow<HabitWithHistory?> =
        items.map { list -> list.firstOrNull { it.habit.id == id } }

    private fun change(id: Long, edit: (HabitWithHistory) -> HabitWithHistory) =
        items.update { list -> list.map { if (it.habit.id == id) edit(it) else it } }

    override suspend fun updateBuildHabit(
        id: Long,
        name: String,
        emoji: String?,
        colorKey: String,
        period: GoalPeriod,
        times: Int,
        firstDayOfWeek: DayOfWeek,
    ) = change(id) {
        require(it.habit.type == HabitType.BUILD)
        it.copy(
            habit = it.habit.copy(name = name.trim(), emoji = emoji, colorKey = colorKey),
            goals = GoalHistory.change(it.goals, period, times, time.today(), firstDayOfWeek),
        )
    }

    override suspend fun updateQuitHabit(id: Long, name: String, emoji: String?, colorKey: String, cleanSince: Instant) =
        change(id) {
            require(QuitRules.checkCleanSince(cleanSince, time.now(), it.slips.minOfOrNull { s -> s.occurredAt }) == null)
            val moved = cleanSince != it.habit.cleanSince
            it.copy(
                habit = it.habit.copy(
                    name = name.trim(), emoji = emoji, colorKey = colorKey, cleanSince = cleanSince,
                    cleanSinceZone = if (moved) time.zone().id else it.habit.cleanSinceZone,
                ),
            )
        }

    override suspend fun archiveHabit(id: Long) = change(id) { it.copy(habit = it.habit.copy(archivedAt = time.now())) }

    override suspend fun restoreHabit(id: Long) = change(id) { it.copy(habit = it.habit.copy(archivedAt = null)) }

    private fun newHabit(type: HabitType, name: String, emoji: String?, colorKey: String, cleanSince: Instant?) = Habit(
        id = (items.value.maxOfOrNull { it.habit.id } ?: 0) + 1,
        type = type, name = name, emoji = emoji, colorKey = colorKey,
        sortOrder = items.value.size, createdAt = time.now(), archivedAt = null,
        cleanSince = cleanSince, cleanSinceZone = cleanSince?.let { time.zone().id },
    )

    override suspend fun addBuildHabit(
        name: String,
        emoji: String?,
        colorKey: String,
        period: GoalPeriod,
        times: Int,
    ): Long {
        val habit = newHabit(HabitType.BUILD, name, emoji, colorKey, cleanSince = null)
        items.update { it + HabitWithHistory(habit, goals = listOf(Goal(time.today(), period, times))) }
        return habit.id
    }

    override suspend fun addQuitHabit(name: String, emoji: String?, colorKey: String, cleanSince: Instant): Long {
        require(QuitRules.checkCleanSince(cleanSince, time.now()) == null)
        val habit = newHabit(HabitType.QUIT, name, emoji, colorKey, cleanSince)
        items.update { it + HabitWithHistory(habit) }
        return habit.id
    }

    override suspend fun addSlip(habitId: Long, occurredAt: Instant, note: String?): Long {
        val item = items.value.single { it.habit.id == habitId }
        require(QuitRules.checkSlipTime(occurredAt, item.habit.cleanSince!!, time.now()) == null)
        val slip = Slip(nextSlipId++, occurredAt, time.zone(), QuitRules.cleanNote(note))
        items.update { list -> list.map { if (it.habit.id == habitId) it.copy(slips = it.slips + slip) else it } }
        return slip.id
    }

    override suspend fun deleteSlip(slipId: Long) {
        items.update { list -> list.map { item -> item.copy(slips = item.slips.filter { it.id != slipId }) } }
    }

    override suspend fun setCompleted(habitId: Long, date: LocalDate, completed: Boolean) {
        items.update { list ->
            list.map {
                if (it.habit.id != habitId) it
                else it.copy(completions = if (completed) it.completions + date else it.completions - date)
            }
        }
    }

    override suspend fun deleteHabit(id: Long) = items.update { list -> list.filter { it.habit.id != id } }
}
