package com.streakforces.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.di.AppContainer
import com.streakforces.app.domain.calc.BadgeStatus
import com.streakforces.app.domain.calc.BuildCalendar
import com.streakforces.app.domain.calc.CleanStreakChart
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.calc.CleanTimeCalculator
import com.streakforces.app.domain.calc.CompletionRate
import com.streakforces.app.domain.calc.CompletionRates
import com.streakforces.app.domain.calc.HabitCalendar
import com.streakforces.app.domain.calc.Milestone
import com.streakforces.app.domain.calc.Moment
import com.streakforces.app.domain.calc.QuitCalendar
import com.streakforces.app.domain.calc.StreakCalculator
import com.streakforces.app.domain.calc.Streak
import com.streakforces.app.domain.calc.StreakBars
import com.streakforces.app.domain.calc.WeekBar
import com.streakforces.app.domain.calc.WeeklyChart
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.monthsBetween
import com.streakforces.app.domain.time.zoneIdOrUtc
import com.streakforces.app.ui.today.MAX_DAYS_BACK
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZonedDateTime

/** The habit's name and look, for the top of the screen. */
data class DetailHeader(
    val id: Long,
    val type: HabitType,
    val name: String,
    val emoji: String?,
    val colorKey: String,
)

/** Numbers for a Build habit. */
data class BuildDetail(
    /** The goal in effect today ("3 days a week"). */
    val goal: Goal,
    val streak: Streak,
    val rates: CompletionRates,
    /** Every checked-off date (used to toggle a day). */
    val doneDates: Set<LocalDate>,
    /** Completions per week, the last [WeeklyChart.WEEKS] weeks, oldest first. */
    val weeks: List<WeekBar> = emptyList(),
)

/** One logged slip, on the clock where it happened. */
data class SlipRow(val id: Long, val at: LocalDateTime, val note: String?)

/** Numbers for a Quit habit. */
data class QuitDetail(
    val clean: CleanTime,
    val bestDays: Long,
    /** When the first clean streak started. */
    val cleanSince: LocalDateTime,
    /** Badges of the current clean streak, earned and upcoming. */
    val badges: List<BadgeStatus>,
    /** Every slip, newest first. */
    val slips: List<SlipRow>,
    /** One bar per clean streak, oldest first (the newest [CleanStreakChart.MAX_BARS]). */
    val streakBars: StreakBars = StreakBars(emptyList(), 0),
)

/** Which "are you sure?" dialog is open. */
sealed interface DetailDialog {
    data object Archive : DetailDialog
    data object Delete : DetailDialog
    data class DeleteSlip(val slip: SlipRow) : DetailDialog
}

data class HabitDetailUiState(
    val today: LocalDate,
    val isLoading: Boolean = true,
    /** The habit was deleted or archived: the screen closes. */
    val isGone: Boolean = false,
    val header: DetailHeader? = null,
    val build: BuildDetail? = null,
    val quit: QuitDetail? = null,
    val calendar: HabitCalendar? = null,
    /** The months the calendar can show, oldest first; the last one is this month. */
    val months: List<YearMonth> = emptyList(),
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val dialog: DetailDialog? = null,
) {
    /** Build habits: a day can be checked off or un-checked up to [MAX_DAYS_BACK] days back. */
    fun canToggle(date: LocalDate): Boolean =
        build != null && date <= today && date >= today.minusDays(MAX_DAYS_BACK.toLong())
}

class HabitDetailViewModel(
    private val habitRepository: HabitRepository,
    private val habitId: Long,
    today: Flow<LocalDate>,
    now: Flow<ZonedDateTime>,
    firstDayOfWeek: Flow<DayOfWeek>,
    initialToday: LocalDate,
) : ViewModel() {

    private val dialog = MutableStateFlow<DetailDialog?>(null)

    /** Set once this screen archived or deleted the habit, so it closes without waiting. */
    private val closed = MutableStateFlow(false)

    val uiState: StateFlow<HabitDetailUiState> =
        combine(
            combine(habitRepository.observeHabit(habitId), today, now, firstDayOfWeek) { habit, date, time, firstDay ->
                buildState(habit, date, time, firstDay)
            },
            dialog,
            closed,
        ) { state, open, isClosed ->
            if (isClosed) state.copy(isGone = true, dialog = null) else state.copy(dialog = open)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HabitDetailUiState(today = initialToday),
        )

    /** Taps on a calendar day: checks it off, or undoes it, within the last [MAX_DAYS_BACK] days. */
    fun toggleDay(date: LocalDate) {
        val state = uiState.value
        val build = state.build ?: return
        if (state.isLoading || !state.canToggle(date)) return
        val done = date !in build.doneDates
        viewModelScope.launch { habitRepository.setCompleted(habitId, date, done) }
    }

    fun askArchive() = open(DetailDialog.Archive)

    fun askDelete() = open(DetailDialog.Delete)

    fun askDeleteSlip(slipId: Long) {
        val slip = uiState.value.quit?.slips?.firstOrNull { it.id == slipId } ?: return
        open(DetailDialog.DeleteSlip(slip))
    }

    fun dismissDialog() {
        dialog.value = null
    }

    /** Confirms whichever dialog is open. */
    fun confirmDialog() {
        val open = dialog.value ?: return
        dialog.value = null
        when (open) {
            DetailDialog.Archive -> close { habitRepository.archiveHabit(habitId) }
            DetailDialog.Delete -> close { habitRepository.deleteHabit(habitId) }
            is DetailDialog.DeleteSlip -> viewModelScope.launch { habitRepository.deleteSlip(open.slip.id) }
        }
    }

    private fun open(which: DetailDialog) {
        if (uiState.value.header != null) dialog.value = which
    }

    private fun close(action: suspend () -> Unit) {
        closed.value = true
        viewModelScope.launch { action() }
    }

    companion object {
        internal fun buildState(
            item: HabitWithHistory?,
            today: LocalDate,
            now: ZonedDateTime,
            firstDayOfWeek: DayOfWeek,
        ): HabitDetailUiState {
            if (item == null || item.habit.archivedAt != null) {
                return HabitDetailUiState(today = today, isLoading = false, isGone = true, firstDayOfWeek = firstDayOfWeek)
            }
            val habit = item.habit
            val header = DetailHeader(habit.id, habit.type, habit.name, habit.emoji, habit.colorKey)
            var build: BuildDetail? = null
            var quit: QuitDetail? = null
            var calendar: HabitCalendar? = null

            when (habit.type) {
                HabitType.BUILD -> {
                    val goal = StreakCalculator.goalOn(item.goals, today)
                    if (goal != null) {
                        build = BuildDetail(
                            goal = goal,
                            streak = StreakCalculator.streak(item.goals, item.completions, today, firstDayOfWeek),
                            rates = CompletionRate.of(item.goals, item.completions, today, firstDayOfWeek),
                            doneDates = item.completions,
                            weeks = WeeklyChart.lastWeeks(item.goals, item.completions, today, firstDayOfWeek),
                        )
                        calendar = BuildCalendar(item.goals, item.completions, today, firstDayOfWeek)
                    }
                }
                HabitType.QUIT -> {
                    val cleanSince = habit.cleanSince
                    if (cleanSince != null) {
                        val start = Moment(cleanSince, zoneIdOrUtc(habit.cleanSinceZone))
                        val clean = CleanTimeCalculator.current(start, item.slips, now)
                        quit = QuitDetail(
                            clean = clean,
                            bestDays = CleanTimeCalculator.bestDays(start, item.slips, now),
                            cleanSince = LocalDateTime.ofInstant(start.at, now.zone),
                            badges = Milestone.all(clean.since.localDate, now.toLocalDate()),
                            slips = item.slips
                                .sortedByDescending { it.occurredAt }
                                .map { SlipRow(it.id, LocalDateTime.ofInstant(it.occurredAt, it.zone), it.note) },
                            streakBars = CleanStreakChart.bars(CleanTimeCalculator.stretches(start, item.slips, now)),
                        )
                        calendar = QuitCalendar(start, item.slips, now, firstDayOfWeek)
                    }
                }
            }

            return HabitDetailUiState(
                today = today,
                isLoading = false,
                header = header,
                build = build,
                quit = quit,
                calendar = calendar,
                months = calendar?.let { monthsBetween(it.firstMonth, it.lastMonth) }.orEmpty(),
                firstDayOfWeek = firstDayOfWeek,
            )
        }

        fun factory(container: AppContainer, habitId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HabitDetailViewModel(
                    habitRepository = container.habitRepository,
                    habitId = habitId,
                    today = container.today,
                    now = container.now,
                    firstDayOfWeek = container.firstDayOfWeek,
                    initialToday = container.timeSource.today(),
                )
            }
        }
    }
}
