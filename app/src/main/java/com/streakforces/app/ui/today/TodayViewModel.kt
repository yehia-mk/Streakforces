package com.streakforces.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.di.AppContainer
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.calc.CleanTimeCalculator
import com.streakforces.app.domain.calc.DayHabitState
import com.streakforces.app.domain.calc.DaySummary
import com.streakforces.app.domain.calc.Milestone
import com.streakforces.app.domain.calc.Moment
import com.streakforces.app.domain.calc.QuitRules
import com.streakforces.app.domain.calc.StreakCalculator
import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.TimeSource
import com.streakforces.app.domain.time.zoneIdOrUtc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** How far back days can be checked off (SPEC.md: "up to 7 days back"). */
const val MAX_DAYS_BACK = 7

/** A Build habit's card on Today, for the selected day. */
data class TodayHabitRow(
    val id: Long,
    val name: String,
    val emoji: String?,
    val colorKey: String,
    /** Checked off on the selected day. */
    val isDone: Boolean,
    /** The current streak (as of today, not the selected day) and its unit. */
    val streak: Int,
    val streakUnit: GoalPeriod,
    /** Weekly/monthly habits: progress in the week/month of the selected day. Null for every-day ones. */
    val progress: RowProgress?,
)

data class RowProgress(
    val done: Int,
    val target: Int,
    val period: GoalPeriod,
    /** True when the progress is for the week/month containing today ("this week"). */
    val isCurrentPeriod: Boolean,
)

/** A Quit habit's card on Today. Its clean time is always "now", whatever day is selected. */
data class QuitHabitRow(
    val id: Long,
    val name: String,
    val emoji: String?,
    val colorKey: String,
    val clean: CleanTime,
    /** When the habit's first clean streak started; slips can't be logged before it. */
    val cleanSince: Instant,
    /** The biggest badge of the current clean streak, or null before the first full day. */
    val latestBadge: Milestone?,
)

/** The open "I slipped" form. */
data class SlipDraft(
    val habitId: Long,
    val habitName: String,
    /** When it happened, on the phone's clock. Defaults to now. */
    val at: LocalDateTime,
    val note: String = "",
    /** The earliest date allowed ("clean since"), for the date picker. */
    val minDate: LocalDate,
    val problem: TimeProblem? = null,
    val isSaving: Boolean = false,
) {
    val canSave: Boolean get() = problem == null && !isSaving
}

/** Shown after a slip is saved: the kind "Fresh start" message, with Undo. */
data class FreshStart(val slipId: Long, val habitName: String)

/** Shown after a habit is archived from its ⋮ menu, with Undo. */
data class ArchivedNotice(val habitId: Long, val habitName: String)

/** A habit waiting for "Delete for good?" to be confirmed. */
data class PendingDelete(val habitId: Long, val habitName: String)

data class TodayUiState(
    val today: LocalDate,
    val selectedDate: LocalDate = today,
    val habits: List<TodayHabitRow> = emptyList(),
    val quitHabits: List<QuitHabitRow> = emptyList(),
    val summary: DaySummary = DaySummary(done = 0, total = 0, allEveryDayDone = false),
    val slipDraft: SlipDraft? = null,
    val freshStart: FreshStart? = null,
    val archived: ArchivedNotice? = null,
    val pendingDelete: PendingDelete? = null,
    val isLoading: Boolean = true,
) {
    val daysBack: Int get() = (today.toEpochDay() - selectedDate.toEpochDay()).toInt()
    val isToday: Boolean get() = selectedDate == today
    val canGoBack: Boolean get() = daysBack < MAX_DAYS_BACK
    val canGoForward: Boolean get() = daysBack > 0
    val isEmpty: Boolean get() = habits.isEmpty() && quitHabits.isEmpty()

    /** The "all done" celebration: every every-day habit is done today (SPEC.md). */
    val showCelebration: Boolean get() = isToday && summary.allEveryDayDone
}

/** Screen-only state that isn't stored in the database. */
private data class LocalUi(
    val slipDraft: SlipDraft? = null,
    val freshStart: FreshStart? = null,
    val archived: ArchivedNotice? = null,
    val pendingDelete: PendingDelete? = null,
)

class TodayViewModel(
    private val habitRepository: HabitRepository,
    private val timeSource: TimeSource,
    today: Flow<LocalDate>,
    now: Flow<ZonedDateTime>,
    firstDayOfWeek: Flow<DayOfWeek>,
) : ViewModel() {

    /** 0 = today, 1 = yesterday, ... up to [MAX_DAYS_BACK]. Follows "today" across midnight. */
    private val daysBack = MutableStateFlow(0)
    private val localUi = MutableStateFlow(LocalUi())

    // While the screen isn't visible for 5+ seconds the flows stop, and they restart (re-reading
    // today's date and the time) when it comes back, so returning to the app is always up to date.
    val uiState: StateFlow<TodayUiState> =
        combine(
            combine(today, habitRepository.observeActiveHabitsWithHistory(), firstDayOfWeek, daysBack, now) {
                    date, habits, firstDay, back, time ->
                buildState(date, date.minusDays(back.toLong()), habits, firstDay, time)
            },
            localUi,
        ) { state, local ->
            state.copy(
                slipDraft = local.slipDraft,
                freshStart = local.freshStart,
                archived = local.archived,
                pendingDelete = local.pendingDelete,
            )
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = TodayUiState(today = timeSource.today()),
            )

    fun previousDay() = daysBack.update { (it + 1).coerceAtMost(MAX_DAYS_BACK) }

    fun nextDay() = daysBack.update { (it - 1).coerceAtLeast(0) }

    fun goToToday() {
        daysBack.value = 0
    }

    /** Checks off (or un-checks) the habit on the selected day. */
    fun setDone(habitId: Long, done: Boolean) {
        val state = uiState.value
        if (state.isLoading || state.daysBack !in 0..MAX_DAYS_BACK) return
        val date = state.selectedDate
        viewModelScope.launch { habitRepository.setCompleted(habitId, date, done) }
    }

    // ---- "I slipped" ----------------------------------------------------------------------

    /** Opens the "I slipped" form for a Quit habit, with the time set to now. */
    fun openSlip(habitId: Long) {
        val row = uiState.value.quitHabits.firstOrNull { it.id == habitId } ?: return
        val cleanSince = row.cleanSince
        val draft = SlipDraft(
            habitId = habitId,
            habitName = row.name,
            at = LocalDateTime.ofInstant(timeSource.now(), timeSource.zone()).truncatedTo(ChronoUnit.MINUTES),
            minDate = cleanSince.atZone(timeSource.zone()).toLocalDate(),
        )
        localUi.update { it.copy(slipDraft = draft.checked(cleanSince)) }
    }

    fun setSlipDate(date: LocalDate) = updateDraft { it.copy(at = LocalDateTime.of(date, it.at.toLocalTime())) }

    fun setSlipTime(time: LocalTime) = updateDraft { it.copy(at = LocalDateTime.of(it.at.toLocalDate(), time)) }

    fun setSlipNote(note: String) = updateDraft { it.copy(note = note.take(QuitRules.MAX_NOTE_LENGTH)) }

    fun cancelSlip() = localUi.update { it.copy(slipDraft = null) }

    fun saveSlip() {
        val draft = localUi.value.slipDraft ?: return
        val cleanSince = habitStart(draft.habitId) ?: return
        val checked = draft.checked(cleanSince)
        if (!checked.canSave) {
            localUi.update { it.copy(slipDraft = checked) }
            return
        }
        localUi.update { it.copy(slipDraft = checked.copy(isSaving = true)) }
        viewModelScope.launch {
            val slipId = try {
                habitRepository.addSlip(draft.habitId, draft.at.atZone(timeSource.zone()).toInstant(), draft.note)
            } catch (_: IllegalArgumentException) {
                // The time stopped being valid between checking and saving (e.g. clock changed).
                localUi.update { it.copy(slipDraft = checked.copy(problem = TimeProblem.IN_FUTURE)) }
                return@launch
            }
            localUi.update { it.copy(slipDraft = null, freshStart = FreshStart(slipId, draft.habitName)) }
        }
    }

    /** Undo on the "Fresh start" message: removes the slip that was just logged. */
    fun undoSlip(slipId: Long) {
        localUi.update { it.copy(freshStart = null) }
        viewModelScope.launch { habitRepository.deleteSlip(slipId) }
    }

    /** The "Fresh start" message went away without Undo. */
    fun freshStartShown() = localUi.update { it.copy(freshStart = null) }

    // ---- ⋮ menu: archive and delete ----------------------------------------------------------

    /** Hides the habit from Today (history kept) and offers Undo. */
    fun archive(habitId: Long) {
        val name = habitName(habitId) ?: return
        localUi.update { it.copy(archived = ArchivedNotice(habitId, name)) }
        viewModelScope.launch { habitRepository.archiveHabit(habitId) }
    }

    /** Undo on the "archived" message: brings the habit back. */
    fun undoArchive(habitId: Long) {
        localUi.update { it.copy(archived = null) }
        viewModelScope.launch { habitRepository.restoreHabit(habitId) }
    }

    /** The "archived" message went away without Undo. */
    fun archivedShown() = localUi.update { it.copy(archived = null) }

    /** Asks "Delete for good?" before deleting anything. */
    fun askDelete(habitId: Long) {
        val name = habitName(habitId) ?: return
        localUi.update { it.copy(pendingDelete = PendingDelete(habitId, name)) }
    }

    fun cancelDelete() = localUi.update { it.copy(pendingDelete = null) }

    /** Deletes the habit that "Delete for good?" was asked about, with all its history. */
    fun confirmDelete() {
        val pending = localUi.value.pendingDelete ?: return
        localUi.update { it.copy(pendingDelete = null) }
        viewModelScope.launch { habitRepository.deleteHabit(pending.habitId) }
    }

    private fun habitName(habitId: Long): String? {
        val state = uiState.value
        return state.habits.firstOrNull { it.id == habitId }?.name
            ?: state.quitHabits.firstOrNull { it.id == habitId }?.name
    }

    private fun updateDraft(change: (SlipDraft) -> SlipDraft) {
        val draft = localUi.value.slipDraft ?: return
        val cleanSince = habitStart(draft.habitId) ?: return
        localUi.update { it.copy(slipDraft = change(draft).checked(cleanSince)) }
    }

    private fun SlipDraft.checked(cleanSince: Instant): SlipDraft =
        copy(problem = QuitRules.checkSlipTime(at.atZone(timeSource.zone()).toInstant(), cleanSince, timeSource.now()))

    private fun habitStart(habitId: Long): Instant? =
        uiState.value.quitHabits.firstOrNull { it.id == habitId }?.cleanSince

    companion object {
        internal fun buildState(
            today: LocalDate,
            selected: LocalDate,
            habits: List<HabitWithHistory>,
            firstDayOfWeek: DayOfWeek,
            now: ZonedDateTime,
        ): TodayUiState {
            val rows = habits
                .filter { it.habit.type == HabitType.BUILD && it.goals.isNotEmpty() }
                .map { toRow(it, today, selected, firstDayOfWeek) }
            val quitRows = habits
                .filter { it.habit.type == HabitType.QUIT && it.habit.cleanSince != null }
                .map { toQuitRow(it, now) }
            val summary = DaySummary.of(rows.map { DayHabitState(isEveryDay = it.progress == null, isDone = it.isDone) })
            return TodayUiState(
                today = today,
                selectedDate = selected,
                habits = rows,
                quitHabits = quitRows,
                summary = summary,
                isLoading = false,
            )
        }

        private fun toQuitRow(item: HabitWithHistory, now: ZonedDateTime): QuitHabitRow {
            val habit = item.habit
            val start = Moment(requireNotNull(habit.cleanSince), zoneIdOrUtc(habit.cleanSinceZone))
            val clean = CleanTimeCalculator.current(start, item.slips, now)
            return QuitHabitRow(
                id = habit.id,
                name = habit.name,
                emoji = habit.emoji,
                colorKey = habit.colorKey,
                clean = clean,
                cleanSince = start.at,
                latestBadge = Milestone.latest(clean.since.localDate, now.toLocalDate()),
            )
        }

        private fun toRow(
            item: HabitWithHistory,
            today: LocalDate,
            selected: LocalDate,
            firstDayOfWeek: DayOfWeek,
        ): TodayHabitRow {
            val streak = StreakCalculator.streak(item.goals, item.completions, today, firstDayOfWeek)
            val goal = StreakCalculator.goalOn(item.goals, selected)
            val progress = if (goal == null || goal.isEveryDay) {
                null
            } else {
                StreakCalculator.progressOn(item.goals, item.completions, selected, firstDayOfWeek)?.let {
                    RowProgress(
                        done = it.done,
                        target = it.target,
                        period = it.period,
                        isCurrentPeriod = today in it.range,
                    )
                }
            }
            return TodayHabitRow(
                id = item.habit.id,
                name = item.habit.name,
                emoji = item.habit.emoji,
                colorKey = item.habit.colorKey,
                isDone = selected in item.completions,
                streak = streak.current,
                streakUnit = streak.unit,
                progress = progress,
            )
        }

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TodayViewModel(
                    habitRepository = container.habitRepository,
                    timeSource = container.timeSource,
                    today = container.today,
                    now = container.now,
                    firstDayOfWeek = container.firstDayOfWeek,
                )
            }
        }
    }
}
