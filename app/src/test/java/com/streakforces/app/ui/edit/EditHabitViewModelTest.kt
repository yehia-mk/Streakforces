package com.streakforces.app.ui.edit

import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The Add form in edit mode (M4). */
@OptIn(ExperimentalCoroutinesApi::class)
class EditHabitViewModelTest {

    // 18:42:30 in Cairo (UTC+2) on Saturday Nov 28, 2026. Monday-first weeks: this week is Nov 23–29.
    private val time = FakeTimeSource("2026-11-28T18:42:30", "Africa/Cairo")
    private val cairo = ZoneId.of("Africa/Cairo")
    private val repository = FakeHabitRepository(time)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun d(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)

    private fun at(local: String, zone: ZoneId = cairo): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    private fun habit(id: Long, type: HabitType, name: String, cleanSince: Instant? = null, zone: String? = null) = Habit(
        id = id, type = type, name = name, emoji = "💪", colorKey = "blue", sortOrder = id.toInt(),
        createdAt = at("2026-11-02T08:00"), archivedAt = null, cleanSince = cleanSince, cleanSinceZone = zone,
    )

    /** "Gym", 3 a week since Mon Nov 2, with the 3 weeks before this one all met. */
    private val gym = HabitWithHistory(
        habit = habit(1, HabitType.BUILD, "Gym"),
        goals = listOf(Goal(d(11, 2), GoalPeriod.WEEK, 3)),
        completions = setOf(
            d(11, 2), d(11, 3), d(11, 4), d(11, 9), d(11, 10), d(11, 11), d(11, 16), d(11, 17), d(11, 18), d(11, 23),
        ),
    )

    /** "Smoking", clean since Nov 20 09:00 in London, one slip on Nov 25 at 21:15 in Cairo. */
    private val londonStart = at("2026-11-20T09:00", ZoneId.of("Europe/London"))
    private val slipAt = at("2026-11-25T21:15")
    private val smoking = HabitWithHistory(
        habit = habit(2, HabitType.QUIT, "Smoking", cleanSince = londonStart, zone = "Europe/London"),
        slips = listOf(Slip(1, slipAt, cairo, "stress")),
    )

    private fun edit(id: Long): AddHabitViewModel {
        repository.items.value = listOf(gym, smoking)
        return AddHabitViewModel(repository, time, habitId = id, firstDayOfWeek = flowOf(DayOfWeek.MONDAY))
    }

    private fun stored(id: Long) = repository.items.value.single { it.habit.id == id }

    @Test
    fun `loads the habit into the form`() = runTest {
        val viewModel = edit(1)
        val state = viewModel.uiState.value
        assertTrue(state.isEditing)
        assertFalse(state.isLoading)
        assertEquals("Gym", state.form.name)
        assertEquals("💪", state.form.emoji)
        assertEquals("blue", state.form.colorKey)
        assertEquals(GoalPeriod.WEEK, state.form.period)
        assertEquals(3, state.form.times)
        assertEquals(10, state.form.monthlyTimes) // untouched default for the other period
        assertFalse(state.goalChanged)
    }

    @Test
    fun `renaming and recoloring keeps the id, goal and check-ins`() = runTest {
        val viewModel = edit(1)
        viewModel.setName(" Gym time ")
        viewModel.setColor("green")
        viewModel.setEmoji(null)
        viewModel.save()

        assertTrue(viewModel.uiState.value.isSaved)
        val saved = stored(1)
        assertEquals("Gym time", saved.habit.name)
        assertEquals("green", saved.habit.colorKey)
        assertNull(saved.habit.emoji)
        assertEquals(gym.goals, saved.goals)
        assertEquals(gym.completions, saved.completions)
        assertEquals(2, repository.items.value.size)
    }

    @Test
    fun `a new weekly goal starts this week and past weeks keep the old one`() = runTest {
        val viewModel = edit(1)
        viewModel.stepTimes(1) // 3 -> 4 a week
        assertTrue(viewModel.uiState.value.goalChanged)
        assertFalse(viewModel.uiState.value.unitChanged)
        viewModel.save()

        assertEquals(
            listOf(Goal(d(11, 2), GoalPeriod.WEEK, 3), Goal(d(11, 23), GoalPeriod.WEEK, 4)),
            stored(1).goals,
        )
    }

    @Test
    fun `switching every day, weekly or monthly is flagged as a new streak`() = runTest {
        val viewModel = edit(1)
        viewModel.setPeriod(GoalPeriod.MONTH)
        assertTrue(viewModel.uiState.value.goalChanged)
        assertTrue(viewModel.uiState.value.unitChanged)
        viewModel.setPeriod(GoalPeriod.WEEK)
        assertFalse(viewModel.uiState.value.goalChanged)
    }

    @Test
    fun `the type can't change while editing`() = runTest {
        val viewModel = edit(1)
        viewModel.setType(HabitType.QUIT)
        assertEquals(HabitType.BUILD, viewModel.uiState.value.form.type)
    }

    @Test
    fun `an untouched clean-since keeps its exact moment and original time zone`() = runTest {
        val viewModel = edit(2)
        // Shown on the phone's clock: 09:00 London = 11:00 Cairo.
        assertEquals(LocalDateTime.parse("2026-11-20T11:00"), viewModel.uiState.value.form.cleanSince)
        viewModel.setName("Cigarettes")
        viewModel.save()

        val saved = stored(2).habit
        assertEquals("Cigarettes", saved.name)
        assertEquals(londonStart, saved.cleanSince)
        assertEquals("Europe/London", saved.cleanSinceZone)
        assertEquals(smoking.slips, stored(2).slips)
    }

    @Test
    fun `moving clean-since earlier saves it in the phone's time zone`() = runTest {
        val viewModel = edit(2)
        viewModel.setCleanSinceDate(d(11, 10))
        viewModel.setCleanSinceTime(LocalTime.of(7, 30))
        viewModel.save()

        val saved = stored(2).habit
        assertEquals(at("2026-11-10T07:30"), saved.cleanSince)
        assertEquals("Africa/Cairo", saved.cleanSinceZone)
    }

    @Test
    fun `clean-since can't move past the first slip`() = runTest {
        val viewModel = edit(2)
        viewModel.setCleanSinceDate(d(11, 26))
        val state = viewModel.uiState.value
        assertEquals(TimeProblem.AFTER_SLIP, state.cleanSinceProblem)
        assertFalse(state.canSave)
        viewModel.save()
        assertEquals(londonStart, stored(2).habit.cleanSince)

        // Just before the slip is fine.
        viewModel.setCleanSinceDate(d(11, 25))
        viewModel.setCleanSinceTime(LocalTime.of(21, 14))
        assertNull(viewModel.uiState.value.cleanSinceProblem)
    }

    @Test
    fun `clean-since can't be in the future when editing either`() = runTest {
        val viewModel = edit(2)
        viewModel.setCleanSinceDate(d(11, 28))
        viewModel.setCleanSinceTime(LocalTime.of(19, 0))
        assertEquals(TimeProblem.IN_FUTURE, viewModel.uiState.value.cleanSinceProblem)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun `archive hides the habit, keeps its history and closes the form`() = runTest {
        val viewModel = edit(1)
        viewModel.archive()
        assertTrue(viewModel.uiState.value.isSaved)
        assertNotNull(stored(1).habit.archivedAt)
        assertEquals(gym.completions, stored(1).completions)
    }

    @Test
    fun `delete removes only that habit and closes the form`() = runTest {
        val viewModel = edit(1)
        viewModel.delete()
        assertTrue(viewModel.uiState.value.isSaved)
        assertEquals(listOf(2L), repository.items.value.map { it.habit.id })
    }

    @Test
    fun `a habit that no longer exists closes the form`() = runTest {
        repository.items.value = emptyList()
        val viewModel = AddHabitViewModel(repository, time, habitId = 99)
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @Test
    fun `archive and delete do nothing on a new habit`() = runTest {
        val viewModel = AddHabitViewModel(repository, time)
        viewModel.archive()
        viewModel.delete()
        assertFalse(viewModel.uiState.value.isSaved)
        assertFalse(viewModel.uiState.value.isEditing)
    }
}
