package com.streakforces.app.ui.edit

import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class AddHabitViewModelTest {

    // 18:42:30 in Cairo (UTC+2) on Saturday Nov 28.
    private val time = FakeTimeSource("2026-11-28T18:42:30", "Africa/Cairo")
    private val today = LocalDate.of(2026, 11, 28)
    private val repository = FakeHabitRepository(time)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() = AddHabitViewModel(repository, time)

    @Test
    fun `saves a weekly habit with all fields`() = runTest {
        val viewModel = createViewModel()
        viewModel.setName("  Gym ")
        viewModel.setEmoji("💪")
        viewModel.setColor("blue")
        viewModel.setPeriod(GoalPeriod.WEEK)
        viewModel.stepTimes(1) // 3 -> 4
        viewModel.save()

        assertTrue(viewModel.uiState.value.isSaved)
        val saved = repository.items.value.single()
        assertEquals("Gym", saved.habit.name)
        assertEquals(HabitType.BUILD, saved.habit.type)
        assertEquals("💪", saved.habit.emoji)
        assertEquals("blue", saved.habit.colorKey)
        assertEquals(listOf(Goal(today, GoalPeriod.WEEK, 4)), saved.goals)
    }

    @Test
    fun `default is an every-day habit with no icon`() = runTest {
        val viewModel = createViewModel()
        viewModel.setName("Read")
        viewModel.save()
        val saved = repository.items.value.single()
        assertEquals(null, saved.habit.emoji)
        assertEquals("teal", saved.habit.colorKey)
        assertEquals(listOf(Goal.everyDay(today)), saved.goals)
    }

    @Test
    fun `blank name cannot be saved`() = runTest {
        val viewModel = createViewModel()
        viewModel.setName("   ")
        viewModel.save()
        assertFalse(viewModel.uiState.value.isSaved)
        assertEquals(0, repository.items.value.size)
    }

    @Test
    fun `saving twice adds only one habit`() = runTest {
        val viewModel = createViewModel()
        viewModel.setName("Read")
        viewModel.save()
        viewModel.save()
        assertEquals(1, repository.items.value.size)
    }

    @Test
    fun `clean since defaults to now, to the minute`() = runTest {
        val viewModel = createViewModel()
        assertEquals(LocalDateTime.of(2026, 11, 28, 18, 42), viewModel.uiState.value.form.cleanSince)
        assertEquals(today, viewModel.uiState.value.today)
    }

    @Test
    fun `saves a quit habit clean since an earlier date and time`() = runTest {
        val viewModel = createViewModel()
        viewModel.setType(HabitType.QUIT)
        viewModel.setName("Smoking")
        viewModel.setEmoji("🚬")
        viewModel.setCleanSinceDate(LocalDate.of(2026, 11, 25))
        viewModel.setCleanSinceTime(LocalTime.of(21, 15))
        viewModel.save()

        val saved = repository.items.value.single()
        assertEquals(HabitType.QUIT, saved.habit.type)
        assertEquals("Smoking", saved.habit.name)
        // 21:15 Cairo time = 19:15 UTC, stored with the zone it was picked in.
        assertEquals(Instant.parse("2026-11-25T19:15:00Z"), saved.habit.cleanSince)
        assertEquals("Africa/Cairo", saved.habit.cleanSinceZone)
        assertTrue(saved.goals.isEmpty())
    }

    @Test
    fun `clean since in the future cannot be saved`() = runTest {
        val viewModel = createViewModel()
        viewModel.setType(HabitType.QUIT)
        viewModel.setName("Smoking")
        viewModel.setCleanSinceTime(LocalTime.of(18, 43))
        assertEquals(TimeProblem.IN_FUTURE, viewModel.uiState.value.cleanSinceProblem)
        assertFalse(viewModel.uiState.value.canSave)
        viewModel.save()
        assertTrue(repository.items.value.isEmpty())

        viewModel.setCleanSinceTime(LocalTime.of(18, 42))
        assertNull(viewModel.uiState.value.cleanSinceProblem)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun `a future clean since doesn't block a build habit`() = runTest {
        val viewModel = createViewModel()
        viewModel.setType(HabitType.QUIT)
        viewModel.setCleanSinceDate(LocalDate.of(2026, 11, 29))
        viewModel.setType(HabitType.BUILD)
        viewModel.setName("Read")
        assertTrue(viewModel.uiState.value.canSave)
        viewModel.save()
        assertEquals(HabitType.BUILD, repository.items.value.single().habit.type)
    }

    @Test
    fun `quit and build have their own emoji suggestions`() {
        assertTrue("🚬" in suggestedEmoji(HabitType.QUIT))
        assertTrue("📚" in suggestedEmoji(HabitType.BUILD))
        assertEquals(23, suggestedEmoji(HabitType.QUIT).size)
        assertEquals(23, suggestedEmoji(HabitType.BUILD).size)
    }
}
