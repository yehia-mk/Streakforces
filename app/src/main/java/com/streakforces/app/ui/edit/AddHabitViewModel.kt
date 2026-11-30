package com.streakforces.app.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.di.AppContainer
import com.streakforces.app.domain.calc.QuitRules
import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** What the editor is showing: a new habit, or an existing one being edited. */
data class EditTarget(
    val habitId: Long,
    /** The name as saved (dialogs use it, not a half-typed new one). */
    val savedName: String,
    /** The goal in effect before editing (Build habits), to explain what a change does. */
    val originalGoal: Goal?,
    /** The earliest logged slip (Quit habits): "clean since" can't move past it. */
    val firstSlip: Instant?,
)

data class AddHabitUiState(
    val form: HabitForm,
    /** Today on the phone's clock (the latest date "clean since" can be). */
    val today: LocalDate,
    /** Null when adding a new habit. */
    val editing: EditTarget? = null,
    /** Editing: true until the habit has been read from the database. */
    val isLoading: Boolean = false,
    /** Quit habits: set when "clean since" is in the future (or after the first slip). */
    val cleanSinceProblem: TimeProblem? = null,
    val isSaving: Boolean = false,
    /** Set once the habit is stored (or archived/deleted, or gone); the screen then closes. */
    val isSaved: Boolean = false,
) {
    val isEditing: Boolean get() = editing != null

    val canSave: Boolean
        get() = !isLoading && form.canSave && !isSaving &&
            (form.type == HabitType.BUILD || cleanSinceProblem == null)

    /** Editing a Build habit: the goal on screen differs from the one in effect. */
    val goalChanged: Boolean
        get() {
            val original = editing?.originalGoal ?: return false
            return form.type == HabitType.BUILD && (original.period != form.period || original.times != form.times)
        }

    /** The change switches between days, weeks and months, so a new streak starts. */
    val unitChanged: Boolean get() = goalChanged && editing?.originalGoal?.period != form.period
}

/**
 * The Add and Edit habit form. With a [habitId] it loads that habit and saves changes to it;
 * without one it creates a new habit. A habit's type (Build/Quit) can't change once created.
 */
class AddHabitViewModel(
    private val habitRepository: HabitRepository,
    private val timeSource: TimeSource,
    private val habitId: Long? = null,
    private val firstDayOfWeek: Flow<DayOfWeek> = flowOf(DayOfWeek.MONDAY),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddHabitUiState(
            form = HabitForm(cleanSince = nowOnPhone()),
            today = timeSource.today(),
            isLoading = habitId != null,
        ),
    )
    val uiState: StateFlow<AddHabitUiState> = _uiState.asStateFlow()

    /** Editing a Quit habit: the stored start and how it looked in the form when loaded. */
    private var originalCleanSince: Instant? = null
    private var loadedCleanSince: LocalDateTime? = null

    init {
        if (habitId != null) viewModelScope.launch { load(habitId) }
    }

    private suspend fun load(id: Long) {
        val item = habitRepository.getHabit(id)
        if (item == null) {
            _uiState.update { it.copy(isLoading = false, isSaved = true) } // deleted meanwhile
            return
        }
        val form = formFor(item)
        originalCleanSince = item.habit.cleanSince
        loadedCleanSince = form.cleanSince
        _uiState.update {
            it.copy(
                form = form,
                editing = EditTarget(
                    habitId = id,
                    savedName = item.habit.name,
                    originalGoal = item.goals.maxByOrNull { goal -> goal.effectiveFrom },
                    firstSlip = item.slips.minOfOrNull { slip -> slip.occurredAt },
                ),
                isLoading = false,
            )
        }
        updateForm { it }
    }

    private fun formFor(item: HabitWithHistory): HabitForm {
        val habit = item.habit
        val goal = item.goals.maxByOrNull { it.effectiveFrom }
        val defaults = HabitForm()
        return HabitForm(
            type = habit.type,
            name = habit.name,
            emoji = habit.emoji,
            colorKey = habit.colorKey,
            period = goal?.period ?: GoalPeriod.DAY,
            weeklyTimes = goal?.takeIf { it.period == GoalPeriod.WEEK }?.times ?: defaults.weeklyTimes,
            monthlyTimes = goal?.takeIf { it.period == GoalPeriod.MONTH }?.times ?: defaults.monthlyTimes,
            cleanSince = habit.cleanSince
                ?.let { LocalDateTime.ofInstant(it, timeSource.zone()).truncatedTo(ChronoUnit.MINUTES) }
                ?: nowOnPhone(),
        )
    }

    /** Now on the phone's clock, to the minute (so it's never later than the real now). */
    private fun nowOnPhone(): LocalDateTime =
        LocalDateTime.ofInstant(timeSource.now(), timeSource.zone()).truncatedTo(ChronoUnit.MINUTES)

    /** The moment "clean since" on screen stands for. Unchanged when editing = the stored moment. */
    private fun cleanSinceInstant(form: HabitForm): Instant {
        val original = originalCleanSince
        if (original != null && form.cleanSince == loadedCleanSince) return original
        return form.cleanSince.atZone(timeSource.zone()).toInstant()
    }

    private fun cleanSinceProblem(state: AddHabitUiState, form: HabitForm): TimeProblem? =
        QuitRules.checkCleanSince(cleanSinceInstant(form), timeSource.now(), state.editing?.firstSlip)

    private fun updateForm(change: (HabitForm) -> HabitForm) = _uiState.update {
        val form = change(it.form)
        it.copy(form = form, cleanSinceProblem = cleanSinceProblem(it, form), today = timeSource.today())
    }

    fun setType(type: HabitType) {
        if (_uiState.value.isEditing) return // the type is fixed once a habit exists
        updateForm { it.copy(type = type) }
    }

    fun setName(name: String) = updateForm { it.withName(name) }

    fun setEmoji(emoji: String?) = updateForm { it.copy(emoji = emoji) }

    fun setColor(colorKey: String) = updateForm { it.copy(colorKey = colorKey) }

    fun setPeriod(period: GoalPeriod) = updateForm { it.withPeriod(period) }

    fun stepTimes(delta: Int) = updateForm { it.stepTimes(delta) }

    fun setCleanSinceDate(date: LocalDate) = updateForm { it.copy(cleanSince = it.cleanSince.with(date)) }

    fun setCleanSinceTime(time: LocalTime) = updateForm { it.copy(cleanSince = it.cleanSince.with(time)) }

    fun save() {
        val state = _uiState.value
        if (!state.canSave || state.isSaved) return
        val form = state.form
        val cleanSince = cleanSinceInstant(form)
        if (form.type == HabitType.QUIT && cleanSinceProblem(state, form) != null) {
            updateForm { it }
            return
        }
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val editing = state.editing
            try {
                when {
                    editing == null && form.type == HabitType.BUILD -> habitRepository.addBuildHabit(
                        name = form.trimmedName,
                        emoji = form.emoji,
                        colorKey = form.colorKey,
                        period = form.period,
                        times = form.times,
                    )
                    editing == null -> habitRepository.addQuitHabit(
                        name = form.trimmedName,
                        emoji = form.emoji,
                        colorKey = form.colorKey,
                        cleanSince = cleanSince,
                    )
                    form.type == HabitType.BUILD -> habitRepository.updateBuildHabit(
                        id = editing.habitId,
                        name = form.trimmedName,
                        emoji = form.emoji,
                        colorKey = form.colorKey,
                        period = form.period,
                        times = form.times,
                        firstDayOfWeek = firstDayOfWeek.first(),
                    )
                    else -> habitRepository.updateQuitHabit(
                        id = editing.habitId,
                        name = form.trimmedName,
                        emoji = form.emoji,
                        colorKey = form.colorKey,
                        cleanSince = cleanSince,
                    )
                }
            } catch (_: IllegalArgumentException) {
                // The time stopped being valid between checking and saving (e.g. clock changed).
                _uiState.update { it.copy(isSaving = false) }
                updateForm { it }
                return@launch
            }
            _uiState.update { it.copy(isSaving = false, isSaved = true) }
        }
    }

    /** Editing: hides the habit (history kept) and closes the form. */
    fun archive() = finishWith { habitRepository.archiveHabit(it) }

    /** Editing: permanently deletes the habit and its history, and closes the form. */
    fun delete() = finishWith { habitRepository.deleteHabit(it) }

    private fun finishWith(action: suspend (Long) -> Unit) {
        val state = _uiState.value
        val id = state.editing?.habitId ?: return
        if (state.isSaving || state.isSaved) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            action(id)
            _uiState.update { it.copy(isSaving = false, isSaved = true) }
        }
    }

    companion object {
        fun factory(container: AppContainer, habitId: Long? = null): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AddHabitViewModel(container.habitRepository, container.timeSource, habitId, container.firstDayOfWeek)
            }
        }
    }
}

private fun LocalDateTime.with(date: LocalDate): LocalDateTime = LocalDateTime.of(date, toLocalTime())

private fun LocalDateTime.with(time: LocalTime): LocalDateTime = LocalDateTime.of(toLocalDate(), time)
