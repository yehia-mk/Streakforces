package com.streakforces.app.ui.settings

import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ArchivedHabitsViewModelTest {

    // 23:30 in Cairo on Saturday Nov 28, 2026 (21:30 UTC).
    private val time = FakeTimeSource("2026-11-28T23:30", "Africa/Cairo")
    private val repository = FakeHabitRepository(time)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.createViewModel(): ArchivedHabitsViewModel {
        val viewModel = ArchivedHabitsViewModel(repository, time)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val ArchivedHabitsViewModel.state get() = uiState.value

    @Test
    fun `lists archived habits, newest first, with the date on the phone's calendar`() = runTest {
        val read = repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        val gym = repository.addBuildHabit("Gym", null, "blue", GoalPeriod.WEEK, 3)
        repository.addBuildHabit("Swim", null, "green", GoalPeriod.WEEK, 2)
        repository.archiveHabit(read)
        time.advance(Duration.ofHours(1)) // 00:30 Nov 29 in Cairo, still Nov 28 in UTC
        repository.archiveHabit(gym)

        val viewModel = createViewModel()
        assertEquals(listOf("Gym", "Read"), viewModel.state.habits.map { it.name })
        assertEquals(LocalDate.of(2026, 11, 29), viewModel.state.habits.first().archivedOn)
        assertEquals(LocalDate.of(2026, 11, 28), viewModel.state.habits.last().archivedOn)
        assertEquals(LocalDate.of(2026, 11, 29), viewModel.state.today)
    }

    @Test
    fun `the archive date follows the phone's current time zone`() = runTest {
        val read = repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.archiveHabit(read) // 21:30 UTC on Nov 28
        time.zoneId = ZoneId.of("Asia/Tokyo") // already 06:30 on Nov 29 there
        val viewModel = createViewModel()
        assertEquals(LocalDate.of(2026, 11, 29), viewModel.state.habits.single().archivedOn)
    }

    @Test
    fun `restore brings a habit back with its check-ins`() = runTest {
        val read = repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.setCompleted(read, LocalDate.of(2026, 11, 27), true)
        repository.setCompleted(read, LocalDate.of(2026, 11, 28), true)
        repository.archiveHabit(read)
        val viewModel = createViewModel()

        viewModel.restore(read)
        assertTrue(viewModel.state.habits.isEmpty())
        assertEquals("Read", viewModel.state.restoredName)
        viewModel.restoredShown()
        assertNull(viewModel.state.restoredName)

        val back = repository.items.value.single()
        assertNull(back.habit.archivedAt)
        assertEquals(setOf(LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 28)), back.completions)
    }

    @Test
    fun `delete from the archive asks first and removes only that habit`() = runTest {
        val read = repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        val gym = repository.addBuildHabit("Gym", null, "blue", GoalPeriod.WEEK, 3)
        repository.archiveHabit(read)
        repository.archiveHabit(gym)
        val viewModel = createViewModel()

        viewModel.askDelete(read)
        assertEquals("Read", viewModel.state.pendingDelete?.name)
        viewModel.cancelDelete()
        assertEquals(2, viewModel.state.habits.size)

        viewModel.askDelete(read)
        viewModel.confirmDelete()
        assertNull(viewModel.state.pendingDelete)
        assertEquals(listOf("Gym"), viewModel.state.habits.map { it.name })
        assertEquals(listOf(gym), repository.items.value.map { it.habit.id })
    }
}
