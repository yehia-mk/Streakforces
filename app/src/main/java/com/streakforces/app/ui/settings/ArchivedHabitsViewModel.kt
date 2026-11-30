package com.streakforces.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.di.AppContainer
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** One archived habit in the list. */
data class ArchivedHabitRow(
    val id: Long,
    val name: String,
    val emoji: String?,
    val colorKey: String,
    /** The date it was archived, on the phone's calendar. */
    val archivedOn: LocalDate,
)

data class ArchivedHabitsUiState(
    val today: LocalDate,
    val habits: List<ArchivedHabitRow> = emptyList(),
    val isLoading: Boolean = true,
    /** Shown after Restore: "Read is back on Today." */
    val restoredName: String? = null,
    /** A habit waiting for "Delete for good?" to be confirmed. */
    val pendingDelete: ArchivedHabitRow? = null,
)

private data class LocalUi(val restoredName: String? = null, val pendingDelete: ArchivedHabitRow? = null)

/** Settings → Archived habits: restore (with all history) or delete for good. */
class ArchivedHabitsViewModel(
    private val habitRepository: HabitRepository,
    private val timeSource: TimeSource,
) : ViewModel() {

    private val localUi = MutableStateFlow(LocalUi())

    val uiState: StateFlow<ArchivedHabitsUiState> =
        combine(habitRepository.observeArchivedHabits(), localUi) { habits, local ->
            ArchivedHabitsUiState(
                today = timeSource.today(),
                habits = habits.map { it.toRow() },
                isLoading = false,
                restoredName = local.restoredName,
                pendingDelete = local.pendingDelete,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArchivedHabitsUiState(today = timeSource.today()))

    fun restore(habitId: Long) {
        val row = uiState.value.habits.firstOrNull { it.id == habitId } ?: return
        localUi.update { it.copy(restoredName = row.name) }
        viewModelScope.launch { habitRepository.restoreHabit(habitId) }
    }

    fun restoredShown() = localUi.update { it.copy(restoredName = null) }

    fun askDelete(habitId: Long) {
        val row = uiState.value.habits.firstOrNull { it.id == habitId } ?: return
        localUi.update { it.copy(pendingDelete = row) }
    }

    fun cancelDelete() = localUi.update { it.copy(pendingDelete = null) }

    fun confirmDelete() {
        val row = localUi.value.pendingDelete ?: return
        localUi.update { it.copy(pendingDelete = null) }
        viewModelScope.launch { habitRepository.deleteHabit(row.id) }
    }

    private fun Habit.toRow() = ArchivedHabitRow(
        id = id,
        name = name,
        emoji = emoji,
        colorKey = colorKey,
        archivedOn = requireNotNull(archivedAt).atZone(timeSource.zone()).toLocalDate(),
    )

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { ArchivedHabitsViewModel(container.habitRepository, container.timeSource) }
        }
    }
}
