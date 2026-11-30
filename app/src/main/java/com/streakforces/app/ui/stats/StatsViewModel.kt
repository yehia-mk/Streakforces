package com.streakforces.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.di.AppContainer
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.calc.CleanTimeCalculator
import com.streakforces.app.domain.calc.Heatmap
import com.streakforces.app.domain.calc.HeatmapCalculator
import com.streakforces.app.domain.calc.Moment
import com.streakforces.app.domain.calc.Ranking
import com.streakforces.app.domain.calc.SoFarRate
import com.streakforces.app.domain.calc.Streak
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.zoneIdOrUtc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/** A Build habit in the ranking. [rate] is the last-30-days completion (null = "Not yet"). */
data class RankRow(
    val id: Long,
    val name: String,
    val emoji: String?,
    val colorKey: String,
    val rate: Double?,
    val streak: Streak,
)

/** A Quit habit's totals. */
data class QuitTotalRow(
    val id: Long,
    val name: String,
    val emoji: String?,
    val colorKey: String,
    /** Days since starting without a slip ([CleanTimeCalculator.totalCleanDays]). */
    val totalCleanDays: Long,
    /** The current clean streak. */
    val current: CleanTime,
    val slips: Int,
)

data class StatsUiState(
    val today: LocalDate,
    val isLoading: Boolean = true,
    /** "This week" / "this month" so far (SPEC.md); null = nothing to judge yet. */
    val weekRate: Double? = null,
    val monthRate: Double? = null,
    /** Null when there are no Build habits. */
    val heatmap: Heatmap? = null,
    /** Build habits, strongest first. */
    val ranking: List<RankRow> = emptyList(),
    val quitTotals: List<QuitTotalRow> = emptyList(),
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
) {
    val isEmpty: Boolean get() = !isLoading && ranking.isEmpty() && quitTotals.isEmpty()
}

/** The Stats tab: overall rates, the heatmap, the ranking and clean-day totals, all live. */
class StatsViewModel(
    habitRepository: HabitRepository,
    today: Flow<LocalDate>,
    now: Flow<ZonedDateTime>,
    firstDayOfWeek: Flow<DayOfWeek>,
    initialToday: LocalDate,
) : ViewModel() {

    val uiState: StateFlow<StatsUiState> =
        combine(habitRepository.observeActiveHabitsWithHistory(), today, now, firstDayOfWeek) { habits, date, time, firstDay ->
            buildState(habits, date, time, firstDay)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StatsUiState(today = initialToday),
        )

    companion object {
        internal fun buildState(
            habits: List<HabitWithHistory>,
            today: LocalDate,
            now: ZonedDateTime,
            firstDayOfWeek: DayOfWeek,
        ): StatsUiState {
            val build = habits.filter { it.habit.type == HabitType.BUILD && it.goals.isNotEmpty() }
            val ranking = Ranking.rank(build, today, firstDayOfWeek).map { entry ->
                val habit = entry.item.habit
                RankRow(habit.id, habit.name, habit.emoji, habit.colorKey, entry.rate, entry.streak)
            }
            val quitTotals = habits
                .filter { it.habit.type == HabitType.QUIT && it.habit.cleanSince != null }
                .map { item ->
                    val habit = item.habit
                    val start = Moment(habit.cleanSince!!, zoneIdOrUtc(habit.cleanSinceZone))
                    QuitTotalRow(
                        id = habit.id,
                        name = habit.name,
                        emoji = habit.emoji,
                        colorKey = habit.colorKey,
                        totalCleanDays = CleanTimeCalculator.totalCleanDays(start, item.slips, now),
                        current = CleanTimeCalculator.current(start, item.slips, now),
                        slips = item.slips.size,
                    )
                }
            return StatsUiState(
                today = today,
                isLoading = false,
                weekRate = SoFarRate.of(build, GoalPeriod.WEEK, today, firstDayOfWeek),
                monthRate = SoFarRate.of(build, GoalPeriod.MONTH, today, firstDayOfWeek),
                heatmap = if (build.isEmpty()) null else HeatmapCalculator.of(build, today, firstDayOfWeek),
                ranking = ranking,
                quitTotals = quitTotals,
                firstDayOfWeek = firstDayOfWeek,
            )
        }

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StatsViewModel(
                    habitRepository = container.habitRepository,
                    today = container.today,
                    now = container.now,
                    firstDayOfWeek = container.firstDayOfWeek,
                    initialToday = container.timeSource.today(),
                )
            }
        }
    }
}
